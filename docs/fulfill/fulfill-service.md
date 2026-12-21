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

代码分层：`fulfillment/domain`（聚合、状态机、仓储端口）→ `fulfillment/application`（建单、查询、发货、确认发货、签收应用服务）
→ `fulfillment/infrastructure`（PO/Mapper/仓储实现、Kafka 消费者）→ `fulfillment/controller`（HTTP 接口）
→ `logistics`（物流轨迹：网关端口 + 桩实现、轨迹落库、回调验签）→ `outbox`（本地消息表投递）。

数据表：`fulfillment_order`（履约单）、`fulfillment_order_item`（履约商品明细 + 进度）、
`fulfillment_order_receiver`（收货地址快照）、`shipment`（包裹）、`shipment_item`（发货明细）、
`logistics_track`（物流轨迹）、`shipment_operation`（发货操作幂等）、`outbox_message`。

所有表**没有 `deleted` 列**，因此本服务不配置 `mybatis-plus.global-config.db-config.logic-delete-field`，
实体也不标注 `@TableLogic`（与 pay-service 一致）。

## 2. 领域模型与状态机

### 2.1 履约单 `fulfillment_order`

一笔交易店铺订单对应一张履约单：`UNIQUE KEY uk_tenant_order(tenant_id, order_id)`，同时是消费幂等键。

| status | 含义 | 触发 |
| --- | --- | --- |
| 10 | 待履约 | 订单已支付事件建单 |
| 20 | 处理中 | 存在 20 待发货包裹（数量已被占用但未交给物流） |
| 30 | 部分发货 | 已确认发货数量 > 0 且仍有待发数量 |
| 40 | 全部发货 | 待发数量 = 0（`all_shipped_at` 落时间） |
| 50 | 部分签收 | 已签收数量 > 0 且未全部签收 |
| 60 | 已完成 | 已签收 + 已取消 = 应履约总量（`completed_at`），投递 `FULFILLMENT_COMPLETED` |
| 70 | 已取消 | 发货前取消（V1 只写测试数据） |

数量口径（DDL CHECK 约束保证）：

- `total_quantity` = 应履约总数量（建单时按明细汇总）
- `shipped_quantity` = **已确认发货**数量（只有「确认发货」与「建单即带运单号」才累加），只增不减
- `received_quantity` ≤ `shipped_quantity`；`cancelled_quantity` 与 `shipped_quantity` 之和 ≤ `total_quantity`
- 待发数量 `pending = total - shipped - cancelled`
- 已占用数量 `reserved` = 该履约单下 20 待发货包裹的 `shipment_item.quantity` 汇总（派生值，不落库）
- 可分配数量 `available = pending - reserved`：新建包裹只能使用 `available`，避免同一数量被重复分配

### 2.2 履约商品明细 `fulfillment_order_item`

`UNIQUE KEY uk_fulfillment_order_order_item(tenant_id, fulfillment_order_id, order_item_id)`：
`order_item_id` 是交易订单商品明细 ID（跨服务外部引用），店铺发货按它指定数量。

### 2.3 包裹 `shipment`

`UNIQUE KEY uk_tenant_shipment_no`、`uk_tenant_carrier_tracking(tenant_id, carrier_code, tracking_no)`。

| status | 含义 | 触发 |
| --- | --- | --- |
| 20 | 待发货 | 创建包裹时未提供运单号（只占用数量，不计入已发） |
| 30 | 已发货 | 创建包裹时提供 `carrier_code + tracking_no`，或对 20 包裹执行「确认发货」（写 `shipped_at`） |
| 40 | 运输中 | 轨迹节点 `COLLECTED` / `IN_TRANSIT` |
| 50 | 派送中 | 轨迹节点 `OUT_FOR_DELIVERY` |
| 60 | 已签收 | 物流回调 / 店铺手工签收 / C 端确认收货（写 `signed_*`） |
| 70 | 物流异常 | 轨迹节点 `EXCEPTION`（仅标记，不改变履约进度） |
| 80 | 已取消 | 预留，V1 不写入 |

包裹状态只做单向推进：30 → 40 → 50；异常节点把包裹置 70 后不再回退；签收是终态。
收货地址在包裹创建时从 `fulfillment_order_receiver` 复制（`receiver_*` 列 NOT NULL），之后只读包裹快照。

### 2.4 发货操作幂等 `shipment_operation`

`UNIQUE KEY uk_tenant_operation_key(tenant_id, operation_type, idempotency_key)`；
`request_hash` 是请求规范化（字段固定顺序 + 明细按 `orderItemId` 升序）后的 SHA-256，
用于区分「同键同参重放」与「同键异参」。operation_type：1 创建包裹、2 确认发货、4 确认签收
（3 取消包裹预留）。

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

详情返回履约单主体、商品明细（含待发/已占用/可分配数量）、收货地址快照与已创建包裹（含包裹明细、签收信息）。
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
4. 汇总本履约单 20 待发货包裹的占用数量，计算每条明细可用数量 = 待发 - 已占用。
5. 校验明细：`orderItemId` 必须属于本履约单、不重复、数量 > 0、数量 ≤ 可用数量（否则 47022）。
6. 写 `shipment_operation`（1 处理中）→ 写 `shipment` + `shipment_item`（按 `fulfillmentOrderItemId` 升序）。
7. 推进状态：未带运单号只占用数量（不累加 `shipped_quantity`），存在 20 包裹 → 20 处理中；
   带运单号等同于建单即确认发货，累加已发数量，待发为 0 → 40 全部发货，其余 → 30 部分发货。
8. `shipment_operation` 置 2 成功（记录包裹与结果快照）。
9. 写 Outbox：包裹 30 → `FULFILLMENT_SHIPPED`；包裹 20 → `SHIPMENT_CREATED`；提交后立即投递。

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
只占用数量、不推进交易侧履约进度；提供时创建 30 已发货包裹并投递 `fulfillment-order-shipped`。

### 3.4 确认发货

```
POST /v1/fulfill/shop/fulfillments/{fulfillmentNo}/shipments/{shipmentNo}/dispatch
Header: Idempotency-Key
{"carrierCode":"SF","carrierName":"顺丰速运","trackingNo":"SF1234567890"}
```

事务内顺序：

1. 锁定履约单 → 锁定包裹（固定顺序，明细按主键升序更新）。
2. 幂等键裁决（`operation_type = 2`）：同键同参重放返回既有包裹，异参 47026，处理中 47027。
3. 校验：履约单处于 10/20/30；包裹必须是 20 待发货（否则 47018）；物流公司编码与运单号必填（47024）；
   运单号未被占用（47023）。
4. 包裹置 30 已发货并写入 `carrier_* / tracking_no / shipped_at`。
5. 累加明细与履约单 `shipped_quantity`（乐观锁 `version`）：待发为 0 → 40 全部发货 + `all_shipped_at`，
   否则 → 30 部分发货。
6. 写 Outbox `FULFILLMENT_SHIPPED`（`partial` 表示是否仍有待发数量）。

### 3.5 物流轨迹

| 入口 | 接口 | 鉴权 | source_type |
| --- | --- | --- | --- |
| 店铺手工录入 | `POST /v1/fulfill/shop/fulfillments/{fulfillmentNo}/shipments/{shipmentNo}/tracks` | 店铺令牌 + `fulfill:shop:fulfillment:ship` | 3 |
| 主动同步 | `POST /v1/fulfill/shop/fulfillments/{fulfillmentNo}/shipments/{shipmentNo}/tracks/sync` | 店铺令牌 + `fulfill:shop:fulfillment:ship` | 2 |
| 服务商回调 | `POST /v1/fulfill/logistics/callback` | `X-Logistics-Signature` 验签（白名单） | 1 |
| 轨迹查询 | `GET /v1/fulfill/shop/fulfillments/{fulfillmentNo}/shipments/{shipmentNo}/tracks` | 店铺令牌 + `fulfill:shop:fulfillment:detail` | - |

手工录入请求：

```json
{"trackStatus":"IN_TRANSIT","trackDescription":"运输中，已到达宁波转运中心",
 "location":"宁波转运中心","occurredAt":"2026-01-01T16:00:00"}
```

- 节点编码只接受 `COLLECTED / IN_TRANSIT / OUT_FOR_DELIVERY / SIGNED / EXCEPTION`（未知编码 47032）。
- 只有 30/40/50/70 的包裹可记录轨迹（20 待发货/10/60/80 返回 47018）。
- 幂等：`uk_tenant_carrier_provider_event(tenant_id, carrier_code, provider_event_id)`；服务商未提供事件 ID 时
  使用事件指纹 `FP:{sha256(carrier_code|tracking_no|track_status|occurred_at)}`，重复事件静默跳过。
- 状态推进：`COLLECTED/IN_TRANSIT` → 40，`OUT_FOR_DELIVERY` → 50，`EXCEPTION` → 70（仅标记）；
  只允许单向前进，签收节点 `SIGNED` 交给签收链路处理。
- 主动同步调用 `LogisticsProviderGateway`（V1 为桩实现，按发货时间生成确定性节点，重复同步由指纹去重）。

回调契约（`X-Logistics-Signature = hex(HMAC-SHA256(rawBody, callback-secret))`）：

```json
{"carrierCode":"SF","trackingNo":"SF1234567890","providerEventId":"EVT-1",
 "trackStatus":"IN_TRANSIT","trackDescription":"已到达宁波转运中心",
 "location":"宁波转运中心","occurredAt":"2026-01-01T16:00:00"}
```

回调不带租户：按 `carrier_code + tracking_no` 定位包裹（`uk_tenant_carrier_tracking`），
验签失败返回 47033，包裹不存在返回 47017，报文非法返回 47032；`trackStatus = SIGNED` 时
在同一事务内进入签收链路。送货节点可携带 `occurredAt` 为 ISO-8601 文本或毫秒时间戳。

### 3.6 确认签收

| 入口 | 接口 | 来源 source | 幂等 |
| --- | --- | --- | --- |
| 物流回调 | `POST /v1/fulfill/logistics/callback`（`trackStatus=SIGNED`） | 1 | 事件指纹/事件 ID |
| 店铺手工签收 | `POST /v1/fulfill/shop/fulfillments/{fulfillmentNo}/shipments/{shipmentNo}/receive` | 2 | `Idempotency-Key` + `operation_type = 4` |
| C 端确认收货 | `POST /v1/fulfill/orders/{orderNo}/receive` | 3 | 已完成订单幂等返回 |

事务内顺序（固定加锁顺序）：

1. 锁定履约单 → 锁定包裹 → 明细按主键升序更新。
2. 包裹必须处于 30/40/50/70（其它状态返回 47041；已签收包裹幂等跳过）。
3. 包裹置 60 已签收，写 `signed_at / signed_source / signed_by`。
4. 按 `shipment_item.quantity` 回写明细与履约单 `received_quantity`。
5. `received + cancelled = total` → 履约单 60 已完成 + `completed_at`，写 Outbox `FULFILLMENT_COMPLETED`
   （topic `fulfillment-order-received`，交易订单 → 50 已完成）；否则 → 50 部分签收。

C 端确认收货会签收该订单下全部在途包裹；若没有可签收包裹返回 47041，已完成订单直接返回当前详情。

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
| `FULFILLMENT_COMPLETED` | `fulfillment-order-received` | 履约单 60 已完成 | 交易服务消费：40 履约中 → 50 已完成 |

`FULFILLMENT_SHIPPED` 载荷：`tenantId / shopId / fulfillmentNo / orderId / orderNo / shipmentNo /
shipmentStatus / carrierCode / carrierName / trackingNo / shippedQuantity / fulfillmentStatus / partial / shippedAtMillis`。
事件 ID 按包裹维度唯一（`FULFILLMENT-SHIPPED:{fulfillmentNo}:{shipmentNo}`），消费端按状态幂等。

`FULFILLMENT_COMPLETED` 载荷：`tenantId / shopId / fulfillmentNo / orderId / orderNo / totalQuantity /
receivedQuantity / fulfillmentStatus / completedAtMillis`；事件 ID 按履约单唯一
（`FULFILLMENT-COMPLETED:{fulfillmentNo}`），一张履约单只会完成一次。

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
| 47018 | 包裹当前状态不允许该操作 | 409 |
| 47021 | 发货商品明细不合法 | 400 |
| 47022 | 发货数量超出可分配数量 | 409 |
| 47023 | 物流单号已被其他包裹占用 | 409 |
| 47024 | 物流公司编码与运单号必须同时提供或同时为空 | 400 |
| 47025 | 履约单或包裹已被修改，请重试 | 409 |
| 47026 | 幂等键重复但请求参数不一致 | 409 |
| 47027 | 相同幂等键的请求正在处理中 | 409 |
| 47032 | 物流轨迹载荷不合法 | 400 |
| 47033 | 物流回调验签失败 | 401 |
| 47034 | 物流服务商调用失败 | 502 |
| 47041 | 包裹或履约单当前状态不允许签收 | 409 |

## 6. 联调与测试数据

```bash
# 建库建表
mysql -h <host> -uroot -p < fulfill-service/sql/fulfill_db.sql
# 预置履约单/包裹测试数据（与 trade_test_data.sql 的订单对应）
mysql -h <host> -uroot -p < fulfill-service/sql/fulfill_test_data.sql
```

`fulfill_test_data.sql` 覆盖：20 处理中（已占用 1 件，剩余可分配 1 件）、30 部分发货（可补发）、
60 已完成（已签收，不可再发货）、70 已取消（不可发货），以及物流轨迹（手工录入/主动查询/回调）
与签收包裹用于详情与轨迹回显。

联调链路：

1. 交易侧支付成功 → `trade-order-paid` → 履约单自动创建（`FO{雪花ID}`，状态 10）。
2. 店铺创建发货单（不带运单号 = 20 待发货，只占用数量；带运单号 = 直接 30 已发货）。
3. 20 包裹调用「确认发货」→ 30 已发货并投递 `fulfillment-order-shipped` → 交易订单 40 履约中。
4. 物流节点通过手工录入/主动同步/回调写入，包裹 30 → 40 → 50；异常节点标记 70。
5. 签收（回调 / 店铺 / C 端）→ 包裹 60；全部签收后履约单 60 并投递 `fulfillment-order-received`
   → 交易订单 50 已完成。

## 7. V1 边界

- 物流服务商为桩实现（`fulfill.logistics.provider.stub.*`），不发起真实外网请求；运单号仍由店铺录入。
- 回调验签使用共享密钥 HMAC-SHA256；接入真实服务商时替换 `LogisticsProviderGateway` 实现。
- 包裹取消（80）与发货前取消履约仅预留表结构，V1 不提供写入口。
- `shipped_quantity` 只在确认发货时累加；建包裹只占用数量，避免同一数量被重复分配。
- 收货地址只使用建单快照，任何阶段都不回查用户当前默认地址。
