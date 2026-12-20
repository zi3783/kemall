# 履约服务（fulfill-service）

## 1. 职责与端口

fulfill-service 是独立履约域服务：消费交易订单已支付事件创建履约单，向店铺提供履约单查询与
发货（拆包）能力，并通过本地消息表（Outbox）把发货结果回投交易服务。不参与 Seata 全局事务，
不读取交易/支付/商品库。

| 项 | 值 |
| --- | --- |
| HTTP 端口 | 8090 |
| 应用名 | `fulfill-service` |
| 数据库 | `fulfill_db`（`fulfill-service/sql/fulfill_db.sql`） |
| Kafka group | `fulfill-service` |
| 模块 | `fulfill-api`（对外契约，当前无同步 RPC）、`fulfill-server`（实现） |

代码分层：`fulfillment/domain`（聚合、状态机、仓储端口）→ `fulfillment/application`（建单、查询、发货应用服务）
→ `fulfillment/infrastructure`（PO/Mapper/仓储实现、Kafka 消费者）→ `fulfillment/controller`（HTTP 接口）
→ `outbox`（本地消息表投递）。

数据表：`fulfillment_order`（履约单）、`fulfillment_order_item`（履约商品明细 + 进度）、
`fulfillment_order_receiver`（收货地址快照）、`shipment`（包裹）、`shipment_item`（发货明细）、
`logistics_track`（物流轨迹，V1 未写入）、`shipment_operation`（发货操作幂等）、`outbox_message`。

所有表**没有 `deleted` 列**，因此本服务不配置 `mybatis-plus.global-config.db-config.logic-delete-field`，
实体也不标注 `@TableLogic`（与 pay-service 一致）。

## 2. 领域模型与状态机

### 2.1 履约单 `fulfillment_order`

一笔交易店铺订单对应一张履约单：`UNIQUE KEY uk_tenant_order(tenant_id, order_id)`，同时是消费幂等键。

| status | 含义 | V1 触发 |
| --- | --- | --- |
| 10 | 待履约 | 订单已支付事件建单 |
| 20 | 处理中 | 存在未发运的待发货包裹（无运单号） |
| 30 | 部分发货 | 已发数量 > 0 且仍有待发数量 |
| 40 | 全部发货 | 待发数量 = 0（`all_shipped_at` 落时间） |
| 50 / 60 / 70 | 部分签收 / 已完成 / 已取消 | 留给签收与取消阶段，V1 只写入 70 的测试数据 |

数量口径（DDL CHECK 约束保证）：

- `total_quantity` = 应履约总数量（建单时按明细汇总）
- `shipped_quantity` = 已分配给包裹的数量，只增不减
- `received_quantity` ≤ `shipped_quantity`；`cancelled_quantity` 与 `shipped_quantity` 之和 ≤ `total_quantity`
- 待发数量 `pending = total - shipped - cancelled`；包裹只能使用待发数量

### 2.2 履约商品明细 `fulfillment_order_item`

`UNIQUE KEY uk_fulfillment_order_order_item(tenant_id, fulfillment_order_id, order_item_id)`：
`order_item_id` 是交易订单商品明细 ID（跨服务外部引用），店铺发货按它指定数量。

### 2.3 包裹 `shipment`

`UNIQUE KEY uk_tenant_shipment_no`、`uk_tenant_carrier_tracking(tenant_id, carrier_code, tracking_no)`。

| status | 含义 | V1 触发 |
| --- | --- | --- |
| 20 | 待发货 | 创建包裹时未提供运单号 |
| 30 | 已发货 | 创建包裹时提供 `carrier_code + tracking_no`（同时写 `shipped_at`） |
| 40 ~ 80 | 运输中 / 派送中 / 已签收 / 异常 / 已取消 | 留给物流轨迹与签收阶段 |

收货地址在包裹创建时从 `fulfillment_order_receiver` 复制（`receiver_*` 列 NOT NULL），之后只读包裹快照。

### 2.4 发货操作幂等 `shipment_operation`

`UNIQUE KEY uk_tenant_operation_key(tenant_id, operation_type, idempotency_key)`；
`request_hash` 是请求规范化（字段固定顺序 + 明细按 `orderItemId` 升序）后的 SHA-256，
用于区分「同键同参重放」与「同键异参」。V1 只写 `operation_type = 1`（创建包裹）。

## 3. 关键链路

### 3.1 创建履约单（消费 `trade-order-paid`）

```
交易入账事务内写 outbox(ORDER_PAID，含 items[] 与 receiver{} 快照)
  → Outbox 立即投递（30s 定时兜底）
  → OrderPaidConsumer（手动 ack）
  → FulfillmentCreateAppService.createFromOrderPaid（单一本地事务）
       ├─ 预检 existsByOrderId（uk_tenant_order）
       ├─ 校验载荷：orderNo / items / 收货人姓名·电话·地址
       ├─ insert fulfillment_order + fulfillment_order_item（按 orderItemId 升序）
       │        + fulfillment_order_receiver
       └─ insert outbox(FULFILLMENT_CREATED) → 事务提交后立即投递
```

幂等三层：消费前按 `uk_tenant_order` 预检 → 唯一键冲突兜底（并发重复消费）→ 重复投递直接跳过。
载荷/地址不合法属于不可重试的业务拒绝，记日志后 ack（错误码 47013 / 47016 / 47014）。

缺少收货地址快照的订单不会建履约单（DDL 要求收货快照 NOT NULL），需先补齐 Trade 侧快照后重放事件。

### 3.2 查询履约单

| 场景 | 接口 | 隔离 |
| --- | --- | --- |
| 消费者按交易订单号 | `GET /v1/fulfill/orders/{orderNo}` | tenant + userId 归属校验 |
| 消费者按履约单号 | `GET /v1/fulfill/fulfillments/{fulfillmentNo}` | tenant + userId 归属校验 |
| 店铺履约单列表 | `GET /v1/fulfill/shop/fulfillments?status=&pageNo=&pageSize=` | tenant + shop |
| 店铺履约单详情 | `GET /v1/fulfill/shop/fulfillments/{fulfillmentNo}` | tenant + shop |

详情返回履约单主体、商品明细（含待发数量）、收货地址快照与已创建包裹（含包裹明细）。
列表按 `id` 降序；`pageSize` 默认 20、上限 200；非法 `status` 直接返回 47012。

### 3.3 创建发货单（拆包）

```
POST /v1/fulfill/shop/fulfillments/{fulfillmentNo}/shipments
Header: Idempotency-Key
```

事务内顺序（固定加锁顺序，避免死锁）：

1. 按 `tenant + shop + fulfillmentNo` 锁定履约单行（`FOR UPDATE`）。
2. 幂等键裁决：同键同 hash 且已成功 → 返回既有包裹；同键异 hash → 47026；处理中 → 47027。
3. 校验履约单状态（仅 10 / 20 / 30 可发货；40 及以上返回 47012）与地址快照存在（47014）。
4. 校验明细：`orderItemId` 必须属于本履约单、不重复、数量 > 0、数量 ≤ 该明细待发数量（否则 47022）。
5. 写 `shipment_operation`（1 处理中）→ 写 `shipment` + `shipment_item`（按 `fulfillmentOrderItemId` 升序）。
6. 推进进度：明细 `shipped_quantity` 与履约单 `shipped_quantity` 累加（乐观锁 `version`，冲突返回 47025）；
   存在 20 待发货包裹 → 20 处理中；否则待发为 0 → 40 全部发货，其余 → 30 部分发货。
7. `shipment_operation` 置 2 成功（记录包裹与结果快照）。
8. 写 Outbox：包裹 30 → `FULFILLMENT_SHIPPED`；包裹 20 → `SHIPMENT_CREATED`；提交后立即投递。

运单号唯一性同时由预检与 `uk_tenant_carrier_tracking` 兜底（47023）。
业务校验失败时整个事务回滚，幂等记录不会残留「处理中」。

请求示例：

```json
{
  "carrierCode": "SF",
  "carrierName": "顺丰速运",
  "trackingNo": "SF1234567890",
  "senderName": "测试店铺",
  "senderPhone": "0571-88880000",
  "senderAddress": "杭州市西湖区仓库 1 号",
  "remark": "首次拆包",
  "items": [
    { "orderItemId": 9753, "quantity": 1 }
  ]
}
```

`carrierCode` 与 `trackingNo` 必须同时提供或同时省略（47024）：省略时创建 20 待发货包裹，
不推进交易侧履约进度；提供时创建 30 已发货包裹并投递 `fulfillment-order-shipped`。

## 4. 事件契约

### 4.1 消费：`trade-order-paid`（交易服务 → 履约服务）

```json
{
  "tenantId": 9101, "shopId": 9201, "orderId": 9703, "orderNo": "ORDER-TEST-9703",
  "userId": 9312, "currency": "TWD", "paidAmount": 19900, "paidAtMillis": 1767225600000,
  "items": [
    { "orderItemId": 9753, "skuId": 9401, "spuName": "测试商品-手机",
      "skuName": "黑色 128G", "skuSpec": {"color":"黑"}, "quantity": 2 }
  ],
  "receiver": {
    "receiverName": "测试收货人-A", "receiverPhone": "13800000001",
    "country": "CN", "state": "浙江省", "city": "杭州市", "district": "西湖区",
    "address": "文三路 100 号 1 幢 101 室", "postalCode": "310012"
  }
}
```

### 4.2 投递（履约服务 → 下游）

| 事件类型 | Topic | 触发 | 说明 |
| --- | --- | --- | --- |
| `FULFILLMENT_CREATED` | `fulfillment-order-created` | 建单 | V1 无消费方，留给通知/营销 |
| `FULFILLMENT_SHIPPED` | `fulfillment-order-shipped` | 包裹 30 已发货 | 交易服务消费：30 已支付 → 40 履约中 + 履约进度（`partial`） |
| `SHIPMENT_CREATED` | `fulfillment-shipment-created` | 包裹 20 待发货 | V1 无消费方，留给物流对接 |

`FULFILLMENT_SHIPPED` 载荷：`tenantId / shopId / fulfillmentNo / orderId / orderNo / shipmentNo /
shipmentStatus / carrierCode / trackingNo / shippedQuantity / fulfillmentStatus / partial / shippedAtMillis`。
事件 ID 按包裹维度唯一（`FULFILLMENT-SHIPPED:{fulfillmentNo}:{shipmentNo}`），消费端按状态幂等。

### 4.3 Outbox 投递语义

`outbox_message` 与业务同事务写入；调度抢占用 `locked_until` 租约（2 分钟）+ 原子条件 UPDATE
（0/3 → 1，或租约过期的 1），实例崩溃遗留的「发送中」在租约到期后被接管；失败按 2^retry 分钟退避，
10 次后置死信 4。立即投递在事务提交后异步触发，30 秒定时任务兜底。

## 5. 错误码（47000 段）

| code | 含义 | HTTP |
| --- | --- | --- |
| 47011 | 履约单不存在 | 404 |
| 47012 | 履约单状态不允许该操作 | 409 |
| 47013 | 订单已支付事件载荷不合法 | 400 |
| 47014 | 收货地址信息不完整 | 400 |
| 47015 | 履约单归属校验失败 | 403 |
| 47016 | 履约商品明细不合法 | 400 |
| 47017 | 发货单不存在 | 404 |
| 47021 | 发货商品明细不合法 | 400 |
| 47022 | 发货数量超出待发货数量 | 409 |
| 47023 | 物流单号已被其他包裹占用 | 409 |
| 47024 | 物流公司编码与运单号必须同时提供或同时为空 | 400 |
| 47025 | 履约单已被修改，请重试 | 409 |
| 47026 | 幂等键重复但请求参数不一致 | 409 |
| 47027 | 相同幂等键的请求正在处理中 | 409 |

## 6. 联调与测试数据

```bash
# 建库建表
mysql -h <host> -uroot -p < fulfill-service/sql/fulfill_db.sql
# 预置履约单/包裹测试数据（与 trade_test_data.sql 的订单对应）
mysql -h <host> -uroot -p < fulfill-service/sql/fulfill_test_data.sql
```

`fulfill_test_data.sql` 覆盖：10 待履约（可拆包）、30 部分发货（可补发）、40 全部发货（不可再发货）、
70 已取消（不可发货），以及两个已发货包裹用于详情回显。

联调链路：

1. 交易侧支付成功 → `trade-order-paid` → 履约单自动创建（`FO{雪花ID}`，状态 10）。
2. 店铺调用发货接口（先不带运单号建待发货包裹，或直接带货号发货）。
3. 包裹 30 已发货时投递 `fulfillment-order-shipped` → 交易订单 40 履约中 + 履约进度。

## 7. V1 边界

- 不提供「确认发货」（20 → 30）、取消包裹、签收、物流轨迹回写，这些状态位与表已预留。
- 不做物流服务商对接，运单号由店铺手工录入。
- 履约单与包裹数量以「分配给包裹即计入已发」为准，避免同一待发数量被重复分配。
- 收货地址只使用建单快照，任何阶段都不回查用户当前默认地址。
