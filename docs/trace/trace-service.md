# 交易服务（trace-service）

## 1. 职责与端口

trace-service 是交易域服务：下单（Seata TCC：库存预占 + 订单落库）、订单查询、取消、退款、履约与签收。它与 pay-service 通过 Kafka 事件（异步）与 Dubbo RPC（同步）双向协作。

| 项 | 值 |
| --- | --- |
| HTTP 端口 | 8088 |
| Dubbo 端口 | 20883 |
| 应用名 | `trace-service` |
| 数据库 | `trade_db`（`trace-service/sql/trade_db.sql`） |
| Kafka group | `trace-service` |
| 模块 | `trace-api`（对外 RPC 契约）、`trace-server`（实现） |

代码分层：`order/domain`（订单、退款单、支付记录、状态机、仓储与网关端口）→ `order/application`（应用服务、TCC 动作、事务服务）→ `order/infrastructure`（PO/Mapper/仓储实现、Dubbo 网关、Kafka 消费者）→ `order/controller`（HTTP）；另有 `operation`（操作幂等/重放）、`ordergroup`（订单组）、`outbox`（本地消息表）。

## 2. 订单模型与状态机

### 2.1 订单 `trade_order`

| 字段 | 字典 |
| --- | --- |
| `status` | 10 待库存 / 20 待支付 / 30 已支付 / 40 履约中 / 50 已完成 / 60 已取消 / 70 已关闭 / 80 取消中 |
| `pay_status` | 0 未支付 / 1 部分支付 / 2 已支付 / 3 退款中 / 4 部分退款 / 5 已退款 |
| `fulfillment_status` | 0 未履约 / 1 部分履约 / 2 已发货 / 3 已完成 |
| `cancel_status` | 0 无 / 1 已申请 / 2 处理中 / 3 成功 / 4 异常待恢复 |
| `reservation_status` | 0 无 / 1 预占 / 2 已扣减 / 3 已释放 / 4 过期 / 5 未知 |

一订单对应一个 `order_payment_record`（重新支付时新增 attempt，`payment_attempt_no` 递增）。

`marketing_calculation_no` 记录结算试算批次号（Marketing 服务引用）：一张试算只能下一单，用于优惠金额追溯与对账；优惠明细落在 `order_discount`（`discount_type` 1 活动 / 2 优惠券）。

### 2.2 支付记录 `order_payment_record`

| `payment_status` | 含义 |
| --- | --- |
| 0 | 待支付 |
| 1 | 支付中 |
| 2 | 支付成功 |
| 3 | 已关闭 |
| 4 | 支付失败 |
| 5 | 退款中 |
| 6 | 部分退款 |
| 7 | 已退款 |
| 8 | **支付单创建中**（Confirm 阶段写入的占位，由 Pay 事件终结） |

### 2.3 退款单 `refund_order`

与 Pay 侧 `refund` 一一对应：`id / refund_no` 作为业务身份回填到 `RefundRpcRequest.tradeRefundOrderId / tradeRefundNo`；退款成功后回写 `pay_refund_no`。

| 字段 | 字典 |
| --- | --- |
| `status` | 0 申请中 / 1 审核通过（预留）/ 2 退款处理中 / 3 退款成功 / 4 退款失败 / 5 已关闭 |
| `refund_type` | 1 商品部分退款 / 2 订单全额退款 / 3 订单取消退款 |

本期跳过审核：申请即进入 2 退款处理中。`uk_refund_idempotency(tenant_id, idempotency_key)` 兜底重复建单。

## 3. 关键链路

### 3.1 结算试算 → 下单（Seata TCC）

**结算（只试算，不落交易库）**：`POST /v1/trace/orders/settlement`

```
cart 结算预览 + product SKU 快照（含 categoryId/brandId）
→ 生成 orderGroupNo（多店铺）与每店铺 orderNo（"TO"+雪花）
→ marketing CalculationRpcService.calculate（PREVIEW 快照，10 分钟有效）
→ 返回 calculationNo + 逐店铺 原价/活动优惠/券优惠/应付 + expiresAt
```

订单号在结算时预生成：营销 Confirm 按快照订单号写 `promotion_usage`，支付/取消事件又按真实订单号回查，必须一致。

**下单（只查不算）**：`POST /v1/trace/orders` 携带 `calculationNo`

```
cart 预览 → marketing getByCalculationNo
→ 校验矩阵：PREVIEW 状态 / 未过期 / 店铺分组与行数一致 / 明细原价=单价×数量 / 单号未被占用
→ 明细优惠（活动+券）落 item.discount_amount → order_discount → 金额三等式校验
→ Seata 全局事务
```

```
Try   ：营销权益锁定（marketing TCC tryLock，仅 totalDiscount>0 时建分支）
        → 库存预占（inventory RPC，shopId 升序，all-or-nothing）
Confirm：创建订单 + 明细 + 订单组 + 支付记录占位(status=8) + outbox(创建支付单 + 支付超时)
         → 事务提交后立即投递（30s 定时兜底）
Cancel ：营销券解锁 + 库存/预占释放 + 订单关闭
```

校验矩阵任一失败：`45073`（结算结果已失效）/`45072`（金额不一致）/`45074`（缺少结算结果）/`45075`（结算结果已被使用）。

Confirm 内写两条 outbox：`trade-order-payment-create`（pay 消费建支付单）与 `trade-order-timeout`（`next_retry_at = payment_deadline`，到期后投递触发自动关单）。

### 3.2 支付接入

| 事件 | 消费动作 |
| --- | --- |
| `PAYMENT_CREATED` | 终结占位：Pay `status=4 已关闭` → 记录 3 关闭；否则 → 0 待支付 |
| `PAYMENT_SUCCESS` | 订单入账：`markPaid(paidDelta)`，20 待支付 → 30 已支付 |
| `PAYMENT_FAILED` | 记录标记 FAILED（仅日志与状态回写） |
| `REFUND_RESULT` | 退款结果留口，仅记日志（落库以同步 RPC 为准） |

消费者均为手动 ack：业务拒绝 ack + 日志，基础设施异常抛出由容器重投。

### 3.3 C 端发起支付

`POST /v1/trace/orders/{orderNo}/pay` → `PayInitiateAppService`：

| 支付记录状态 | 动作 |
| --- | --- |
| 8 创建中 / 无支付单号 | `45066` 支付单创建中，请稍后重试 |
| 0 待支付 | Pay `executePayment`（幂等键 `PAYINIT:{orderNo}:{attemptNo}`） |
| 4 失败 | Pay `repayPayment`（新建 attempt max+1） |
| 1 支付中 | 直接返回处理中，不重复扣款 |
| 2/3/5/6/7 | `45067` 订单当前状态不可发起支付 |

### 3.4 退款（异步受理）

```
本地事务 A（一次提交）：
  锁订单 → 校验可退 → 建 refund_order(2 退款处理中) + 明细 + 操作记录
  → outbox REFUND_REQUESTED（eventId=REFUND-REQUEST:{refundNo}，uk 防重）
→ 立即返回「已受理」（refundStatus=2），并触发 outbox 即时投递
      ↓ Kafka trade-refund-request（key=refundNo）
pay-service 执行退款（幂等键 REFUND:{tradeRefundOrderId}）
      ↓ Kafka pay-order-refund-result
PayRefundResultConsumer（本服务）
  ├ refundStatus=2 成功：
  │    库存补偿入库（事务外，幂等键 COMPENSATE:{refundOrderId}；退货款跳过标记见 refund_order.skip_inventory_compensate）
  │    → 本地事务 B：明细/支付记录/订单金额累计 + 退款单成功回写(pay_refund_no, 3) → 退满转 60 已取消
  │    → outbox REFUND_STATUS_CHANGED(3) + ORDER_CANCELLED
  ├ refundStatus=3/4 失败/关闭：退款单置 4 + 操作记录可重试失败（订单停留 80 取消中，可同幂等键重试）
  └ refundStatus=0/1/5：静默跳过（pay 侧收敛任务补发终态结果）
```

幂等：退款请求事件 `uk_outbox_event_id`（同一退款单只发一次）；结果消费以
退款单已成功/已终态直接跳过；库存补偿以退款单为幂等键。
`refund_order.operation_key` 记录受理该退款的订单操作幂等键，供结果消费侧定位 `order_operation`。

### 3.5 取消

统一取消引擎（`CancellationApplicationService`）按状态机推进：

- **未支付**：直接关闭（70 已关闭 / 60 已取消）；
- **已支付**：仅**受理**退款（见 3.4），订单停留 **80 取消中**，
  退款成功事件到达后由 3.4 的事务 B 推进到 60 已取消；无可退金额时直接
  `completeCancelledWithoutRefund`；
- **订单组**：子订单受理成功即计入，组状态按子订单聚合（退款期间保持 60 取消中，
  待子订单退款成功后聚合到 70 已取消 / 80 部分取消）。

### 3.6 秒杀下单（Kafka 消费，复用 TCC）

```
Kafka topic: seckill-order-created（消息中心从 Redis Stream 转发）
载荷：requestNo / tenantId / shopId / userId / activityId / seckillSkuId / skuId / quantity

  1. 读 seckill:req:{requestNo}，非 "1"（成功）直接 ack 丢弃
  2. 读 seckill:sku:{seckillSkuId} 快照（价格以此为准）并校验租户/店铺/活动/SKU/时间窗/状态
  3. product 快照校验：SKU 可售 + sale_mode=2（秒杀专供）
  4. 构造单店铺订单（order_source=2，记录 seckill_* 字段，价格=Redis 秒杀价，无营销优惠）
  5. 复用 GlobalOrderCreateExecutor：库存 TCC 冻结 → 本地落单 → 支付单 outbox → 超时关单事件
```

- **渠道隔离**：`product_sku.sale_mode` 双向校验（普通链路只买 1、秒杀链路只买 2），库存层不区分渠道，靠商品集合互斥避免争抢；
- **地址**：`SeckillReceiverProvider` 测试桩（`trace.seckill.receiver-stub.*`），地址模块接入后替换实现；
- **幂等**：Redis 请求状态 → `uk_seckill_request(tenant_id, seckill_request_no)` → TCC CREATE_ORDER 操作记录 + `uk_order_no`；
- **ack 策略**：请求非成功 / 业务失败 / 唯一键冲突 → ack；基础设施异常 → 不 ack 交容器重试；
- **阶段一缺口**：下单失败与超时关单不回补 Redis 秒杀配额，按「配额总数 − 订单数 − Redis 剩余」后期对账回补。

## 4. HTTP 接口

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/v1/trace/orders/settlement` | **结算试算（产出 calculationNo）** |
| POST | `/v1/trace/orders` | 创建订单（TCC，需 calculationNo） |
| POST | `/v1/trace/order-groups` | 创建订单组（TCC，需 calculationNo） |
| GET | `/v1/trace/orders` | 消费者订单列表 |
| GET | `/v1/trace/orders/{orderNo}` | 订单详情 |
| GET | `/v1/trace/order-groups` / `{groupNo}` | 订单组查询 |
| POST | `/v1/trace/orders/{orderNo}/pay` | **发起支付（C 端）** |
| POST | `/v1/trace/orders/{orderNo}/cancel` | 取消子订单 |
| POST | `/v1/trace/order-groups/{groupNo}/cancel` | 取消订单组 |
| POST | `/v1/trace/orders/{orderNo}/refund` | SKU 维度部分退款 |
| POST | `/v1/trace/orders/{orderNo}/receipt` | 确认收货 |
| GET | `/v1/trace/shop/orders` / `{orderNo}` | 店铺订单列表/详情 |
| POST | `/v1/trace/shop/orders/{orderNo}/cancel` | 店铺取消 |

## 5. 事件与 Topic

| 方向 | Topic | 说明 |
| --- | --- | --- |
| 生产 | `trade-order-payment-create` | pay 建支付单 |
| 生产 | `trade-order-paid` | 支付成功（marketing 核销权益） |
| 生产 | `trade-order-cancelled` | 取消/关单（marketing 释放权益；载荷含 `orderNo` + `orderGroupNo`） |
| 生产 | `trade-order-timeout` | 支付超时自动关单（延时事件） |
| 消费 | `pay-order-payment-created` | 终结支付记录占位 |
| 消费 | `pay-order-payment-success` | 订单入账 20 → 30 |
| 消费 | `pay-order-payment-failed` | 标记支付失败 |
| 消费 | `pay-order-refund-result` | 退款结果留口 |
| 消费 | `seckill-order-created` | 秒杀下单（消息中心从 Redis Stream 转发；价格读 Redis，地址用测试桩） |

### Outbox 投递机制

- 业务事务内写 `outbox_message`（不丢保证）；
- 事务 `afterCommit` 立即投递（虚拟线程 + 本实例非阻塞锁，毫秒级）；
- `OutboxDispatchJob` 每 30s 兜底（Redisson 锁 `trace:job:outbox-dispatch`），负责失败重试、租约接管与延时事件；
- 抢占为原子条件更新（0/3 → 1，或 `locked_until` 过期的 1），`locked_until` 兼作租约（2 分钟）；
- 投递 `acks=all` + `send().get(10s)`；失败 2^n 分钟退避，10 次死信。

## 6. 幂等与并发

| 场景 | 手段 |
| --- | --- |
| 重复下单/取消/退款请求 | `order_operation` 幂等键 + 请求摘要比对（重放/冲突/人工介入） |
| 重复退款建单 | `refund_order.uk_refund_idempotency` |
| 同订单并发退款 | 订单行锁 + 退款金额累计 `refunded + refunding ≤ paid` CHECK |
| 支付记录占位终结 | 事件按 `payment_attempt_no` 定位，重复消费幂等 |
| 超时关单与用户支付并发 | Pay 侧统一加锁顺序（CREATE 门闩 → CLOSE 门闩 → payment 行） |

禁止 `synchronized` 与 MySQL `GET_LOCK`。

## 7. 错误码（45000 段）

| 段 | 含义 |
| --- | --- |
| 45011-45018 | 订单不存在、状态非法、取消不满足、支付记录非法 |
| 4504x | 退款金额超出可退、退款不可用、退款 RPC 失败 |
| 45052 | 退款金额超出剩余可退金额 |
| 45065 | 退款单状态不允许该操作 |
| 45066 | 支付单创建中，请稍后重试 |
| 45067 | 订单当前状态不可发起支付 |
| 45068 | 发起支付执行失败 |
| 45070 | 营销服务调用失败（RPC 不可用/超时） |
| 45071 | 优惠券不可用（透传营销 600xx 原始码） |
| 45072 | 营销优惠金额校验失败（分摊/入参不一致） |
| 45073 | 结算结果已失效，请重新结算（状态/过期/分组或价格变动） |
| 45074 | 缺少结算试算结果（calculationNo 为空或不属于当前用户） |
| 45075 | 结算结果已被使用（单号已占用，需重新结算） |
| 45080 | 秒杀消息内容非法 |
| 45081 | 秒杀请求未成功，忽略本次消息 |
| 45082 | 秒杀商品不可售 |
| 45084 | 秒杀配置缺失或活动已结束 |
| 45085 | 该商品仅支持秒杀购买（普通链路遇到 `sale_mode=2`） |
| 45086 | 非秒杀商品不支持秒杀下单（秒杀链路遇到 `sale_mode!=2`） |

## 8. 配置要点

```yaml
trace:
  order:
    payment-timeout-minutes: 30
  outbox:
    immediate-dispatch-enabled: true   # false 则退回纯 30s 轮询
```

MyBatis-Plus 启用 `logic-delete-field: deleted`（`trade_db` 主要表含 `deleted` 列）；Dubbo Consumer 统一 `check=false, timeout=8000, retries=0`。

## 9. 测试数据

`trace-service/sql/trade_test_data.sql`：

- 订单 9701~9708 覆盖 待支付 / 已支付 / 履约中 / 已关闭 / 已取消 / 支付中 / 支付单创建中（8）；
- 支付记录 9761~9768、退款单 9711~9714（成功 / 处理中 / 取消全额 / 失败）、退款明细 9791~9794；
- 与 `pay-service/sql/pay_test_data.sql`（payment 9601~9608、refund 9661~9664）跨库对应。

执行顺序：`iam permission_test_data.sql` → `product_test_data.sql` → `pay_test_data.sql` → `trade_test_data.sql`；场景矩阵见脚本头部注释。
