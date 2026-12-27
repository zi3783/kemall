# 支付服务（pay-service）

## 1. 职责与端口

pay-service 是独立支付域服务，负责支付单、支付执行尝试、退款单与退款执行尝试，不参与 Seata TCC 全局事务（与交易域通过 Kafka 事件与 Dubbo 同步 RPC 协作）。

| 项 | 值 |
| --- | --- |
| HTTP 端口 | 8089 |
| Dubbo 端口 | 20884（Provider：`PayRpcService`；Consumer：`AccountFundRpcService`，余额支付通道） |
| 应用名 | `pay-service` |
| 数据库 | `pay_db`（`pay-service/sql/pay_db.sql`） |
| Kafka group | `pay-service` |
| 模块 | `pay-api`（RPC 契约与 DTO）、`pay-server`（实现，另依赖 `account-api` 资金命令契约） |

代码分层：`payment/domain`（聚合、状态机、仓储端口、网关端口）→ `payment/application`（应用服务）→ `payment/infrastructure`（PO/Mapper/仓储实现、桩通道、Kafka 消费者）→ `rpc`（Dubbo Provider）→ `outbox`（本地消息表投递）。

## 2. 领域模型与状态机

### 2.1 支付单 `payment`

一订单对应一支付单：`UNIQUE KEY uk_tenant_order(tenant_id, order_id)`。

| status | 含义 |
| --- | --- |
| 0 | 待支付 |
| 1 | 处理中 |
| 2 | 支付成功 |
| 3 | 支付失败 |
| 4 | 已关闭 |
| 5 | 部分退款 |
| 6 | 全额退款 |

资金字段：`amount`、`paid_amount`、`refunding_amount`（退款处理中占用）、`refunded_amount`，DB 约束 `refunding_amount + refunded_amount <= paid_amount`。

### 2.2 支付执行尝试 `payment_attempt`

`UNIQUE KEY uk_payment_attempt_no(payment_id, attempt_no)`、`uk_tenant_request_no(tenant_id, request_no)`。

| status | 含义 |
| --- | --- |
| 0 | 待执行 |
| 1 | 处理中 |
| 2 | 成功 |
| 3 | 明确失败 |
| 4 | 结果未知（须以同 `request_no` 查询确认） |

`request_no = paymentNo + "-" + attemptNo`，重试保持不变，通道按此原子去重。

### 2.3 退款单 `refund`

`UNIQUE KEY uk_tenant_trade_refund_order(tenant_id, trade_refund_order_id)`：交易侧退款单业务身份唯一，是跨服务幂等主键。

| status | 含义 |
| --- | --- |
| 0 | 待退款 |
| 1 | 处理中 |
| 2 | 退款成功 |
| 3 | 明确失败（预占已释放） |
| 4 | 已关闭 |
| 5 | 结果未知（预占保持，须查询确认） |

### 2.4 退款执行尝试 `refund_attempt`

状态字典与 `payment_attempt` 相同；`request_no = refundNo + "-" + attemptNo`。

## 3. 关键链路

### 3.1 创建支付单（异步）

```
trade Confirm 事务写 outbox(trade-order-payment-create)
  → Outbox 立即投递（事务提交后毫秒级，30s 定时兜底）
  → OrderPaymentCreateConsumer（手动 ack）
  → PaymentAppService.createPayment（幂等门闩 CREATE_PAYMENT + uk_tenant_order）
  → 写 outbox PAYMENT_CREATED → pay-order-payment-created
```

与关单的竞态：加锁顺序固定为 **CREATE 门闩 → CLOSE 门闩 → payment 行**，关单登记走唯一索引 `insertIfAbsent` 捕获冲突，后到者锁定读最新状态，不依赖事件先后。

### 3.2 支付执行（两段事务）

```
T1：门闩(EXECUTE_PAYMENT) → 锁 payment → attempt.beginExecute(PENDING→PROCESSING) → payment 处理中
远程 PayProviderGateway.execute()（事务外；PayProviderRouter 按 attempt.providerType 路由）
T2：锁 payment → 锁 attempt → 终态转移 + payment.markPaid/markFailed + outbox(SUCCESS/FAILED)
```

通道路由：`PayProviderRouter`（`@Primary`）按 `providerType` 分发——`ACCOUNT` 走账户余额通道
（`AccountFundGatewayDubboAdapter`，见第 10 节），其余走桩实现（STUB）。
成功回执携带 `providerAccountRef`（余额通道 = 账户 ID）回填 `payment_attempt.provider_account_ref`，
作为退款目标账户凭据。

### 3.3 重新支付

`repayPayment(idempotencyKey, paymentNo, providerType, paymentMethod)`：余额通道收敛 → 锁 payment → 校验不存在 pending/processing 的 attempt → 新建 `attempt_no = max+1` → 同样两段事务执行。余额收敛见第 10.3 节。

### 3.4 退款（事件触发，两段事务）

**入口**：`TradeRefundRequestConsumer` 消费 Trade 的 `trade-refund-request` 事件
（幂等键 `REFUND:{tradeRefundOrderId}`），调用 `PayRefundAppService.refund`；
Trade 不再同步 RPC 调用退款。

```
T1：门闩(CREATE_REFUND) → 锁 payment
    → 校验 status ∈ {2,5} 且 refunding+refunded+amount ≤ paid
    → 查/建 refund（uk_tenant_trade_refund_order 幂等）+ refund_attempt#1
    → payment.reserveRefund(refunding_amount += amount) → commit
远程 PayProviderGateway.refund()（事务外）
T2：锁 payment → refund → attempt
    → 成功：refund 2 + payment.commitRefund（按累计已退 → 5/6）
    → 明确失败：refund 3 + payment.releaseRefund（释放预占，状态不动）
    → 结果未知：refund 5，预占保持，本次不再执行（防重复退款）
    → outbox REFUND_RESULT → pay-order-refund-result
```

加锁顺序统一为 **payment → refund → refund_attempt**，两段事务一致，无死锁环。

**已存在退款单的幂等语义**（消费者重复投递 / 重放）：已成功、结果未知（5）、
明确失败（3）、已关闭（4）均**原样返回既有状态**（不再抛异常），由消费者提交位点；
结果未知由 3.5 的收敛任务补发终态事件。

### 3.5 未知结果收敛任务（`PayRefundUnknownRetryJob`）

退款请求事件消费者对 `refund.status=5(UNKNOWN)` 直接提交位点（避免毒消息阻塞分区），
由定时任务兜底收敛：

```
扫描 refund.status=5（updated_at 升序，batch=pay.refund.unknown-retry.batch-size）
→ prepareUnknownRetryTx：refund FOR UPDATE（仍为 UNKNOWN 才处理）
   → 新建 refund_attempt(max+1)、refund 置 2 处理中 → commit
→ 通道重跑（事务外）→ completeRefundTx 落终态
→ 成功/失败补发 REFUND_RESULT（Trade 据此推进终态）；再次未知则等下一轮
```

并发控制：Redisson 锁 `pay:job:refund-unknown-retry`（多实例单轮互斥），
调度周期 `pay.refund.unknown-retry-interval-millis`（默认 60s）。

## 4. RPC 契约（`PayRpcService`）

| 方法 | 说明 |
| --- | --- |
| `createPayment(idempotencyKey, request)` | 创建支付单（幂等） |
| `queryPayment(paymentNo)` | 查询支付单 |
| `closePayment(idempotencyKey, paymentNo, reasonType)` | 按支付单号关单 |
| `closePaymentByOrder(tenantId, orderId, orderNo, reasonType)` | 按订单号关单（订单号即业务身份，无需额外幂等键） |
| `executePayment(idempotencyKey, request)` | 执行支付（C 端发起；request 含 providerType + paymentMethod） |
| `repayPayment(idempotencyKey, paymentNo, providerType, paymentMethod)` | 重新支付（新建 attempt max+1；余额通道先收敛上一 attempt） |
| `refund(idempotencyKey, request)` | 发起退款 |

`refund` 由 `TradeRefundRequestConsumer` 消费事件触发；返回 `RefundRpcInfo.refundStatus`：
`2` 成功，`3/4` 明确失败，`5` 结果未知（消费者提交位点，由 3.5 收敛任务补发结果）。

## 5. 事件与 Topic

**入站（消费）**

| Topic | 生产方 | 消费者 | 用途 |
| --- | --- | --- | --- |
| `trade-refund-request` | trace-service | `TradeRefundRequestConsumer` | 退款请求（异步退款执行入口），幂等键 `REFUND:{tradeRefundOrderId}` |
| `pay-order-payment-created` | trace-service | `OrderPaymentCreateConsumer` | 创建支付单（订单下单后异步建单） |

**出站（投递）**
| 事件 | Topic | 订阅方 | 用途 |
| --- | --- | --- | --- |
| `PAYMENT_CREATED` | `pay-order-payment-created` | trace-service | 终结订单支付记录占位（8 支付单创建中） |
| `PAYMENT_SUCCESS` | `pay-order-payment-success` | trace-service | 驱动订单入账（20 待支付 → 30 已支付） |
| `PAYMENT_FAILED` | `pay-order-payment-failed` | trace-service | 标记支付记录失败（仅记日志） |
| `REFUND_RESULT` | `pay-order-refund-result` | trace-service / account-service | 交易侧退款落库（异步退款闭环）；账户服务仅消费 `providerType=ACCOUNT && refundStatus=2` 做余额退款入账 |

余额退款载荷新增字段：`providerType`、`paymentMethod`、`accountId`（原支付成功 attempt 的
通道账户回执，余额退款入账目标）、`currency`；交易侧既有字段不变。

`outbox_message.event_id` 全局唯一（`uk_event_id`），事件 ID 形如 `PAYMENT-CREATED:{paymentNo}`、`PAYMENT-SUCCESS:{paymentNo}:{attemptNo}`、`REFUND-RESULT:{refundNo}`。

### 投递机制

- 正常路径：本地事务 `afterCommit` 触发立即投递（虚拟线程，毫秒级）；
- 兜底路径：`OutboxDispatchJob` 每 30s 扫描（Redisson 锁 `pay:job:outbox-dispatch`），负责重试、租约接管与延时事件；
- 抢占：`markDispatching` 原子条件更新（0/3 → 1，或租约过期的 1），`next_retry_at` 兼作租约；
- 投递：`acks=all` + `send().get(10s)`，等价 publisher confirm；
- 失败：retry+1、2^retry 分钟退避、10 次进入死信（4）。

## 6. 幂等与并发

| 场景 | 手段 |
| --- | --- |
| 重复创建支付单 | 幂等门闩 `idempotency_record(tenant, CREATE_PAYMENT, key)` + `uk_tenant_order` |
| 创建/关单并发 | 统一加锁顺序 CREATE 门闩 → CLOSE 门闩 → payment 行 |
| 支付执行重复点击 | `EXECUTE_PAYMENT` 门闩 + attempt 单向状态机（PENDING→PROCESSING 不可逆） |
| 重复退款 | `CREATE_REFUND` 门闩 + `uk_tenant_trade_refund_order` + payment 行锁 |
| 退款金额越界 | payment 行锁串行化 + `refunding+refunded ≤ paid` DB CHECK |
| 结果未知重复退款 | 拒绝重新执行，要求同 `request_no` 查询确认 |

禁止 `synchronized` 与 MySQL `GET_LOCK`。

## 7. 错误码（46000 段）

| 段 | 含义 |
| --- | --- |
| 46011-46019 | 参数、支付单不存在、状态/金额非法、幂等冲突与进行中 |
| 46021 | 关闭原因类型不合法 |
| 46022-46024 | 支付执行冲突、尝试状态非法、无待执行/处理中尝试 |
| 46025 | 桩支付通道执行出错 |
| 46026 | 支付单当前状态不允许退款 |
| 46027 | 退款金额超出可退范围 |
| 46028 | 退款单状态不允许该操作 |

## 8. 配置要点

```yaml
pay:
  provider:
    stub:
      outcome: SUCCESS        # SUCCESS / FAILED / UNKNOWN，模拟通道结果
      delay-ms: 0             # 模拟通道耗时
  outbox:
    dispatch-interval-millis: 30000
    batch-size: 100
    immediate-dispatch-enabled: true   # false 则退回纯 30s 轮询
```

MyBatis-Plus 不配置 `logic-delete-field`（`pay_db` 各表无 `deleted` 列），也不引入 Seata。

## 9. 测试数据

`pay-service/sql/pay_test_data.sql`：支付单 9601~9608（待支付 / 处理中 / 失败 / 已关闭 / 部分退款 / 全额退款）、退款单 9661~9664（成功 / 处理中 / 失败），与 `trace-service/sql/trade_test_data.sql` 的订单 9701~9708、退款单 9711~9714 一一对应。执行顺序与场景矩阵见脚本头部注释。

## 10. 余额支付通道（ACCOUNT）

C 端选择 `paymentMethod=BALANCE` 时，Trade 侧 `PayInitiateAppService` 将其映射为
`providerType=ACCOUNT`（paymentMethod 原样透传，落 `payment.payment_method`），
Pay 经 Dubbo 调用账户服务 `AccountFundRpcService`（account-api）执行资金命令。

### 10.1 编排时序（execute 语义，事务外）

```
execute(attempt)：
① freeze（requestNo = attempt.requestNo，businessNo = paymentNo#attemptNo）
     明确失败（余额不足 53017 等）──▶ FAILED（资金未动）
② freeze 成功 → captureFreeze（requestNo-CAPTURE）
     成功 ──▶ SUCCESS（providerTransactionNo = requestNo-CAPTURE，providerAccountRef = accountId）
     明确失败（资金仍冻结未扣减）→ releaseFreeze（requestNo-RELEASE）
          解冻确认成功 ──▶ FAILED（资金已退回）
          解冻未确认   ──▶ UNKNOWN（保持冻结，禁止再解冻）
     RPC 异常 ──▶ UNKNOWN（保持冻结，禁止解冻）
```

Dubbo 引用：`@DubboReference(check=false, timeout=8000, retries=0)`；账户侧幂等键由
requestNo 派生（冻结 = requestNo，核销 = `-CAPTURE`，解冻 = `-RELEASE`），重试天然安全。

### 10.2 未知结果处置矩阵（UNKNOWN）

| 账户侧操作状态（queryOperation） | 处置 |
| --- | --- |
| `CAPTURE_FROZEN` key `requestNo-CAPTURE` = SUCCESS | 已核销：attempt UNKNOWN → SUCCESS（`confirmSuccessFromUnknown`），payment.markPaid + 投递 PAYMENT_SUCCESS |
| `FREEZE` key `requestNo` = SUCCESS 且未核销 | 冻结在途：先 releaseFreeze（`requestNo-RELEASE`），确认解冻后再新建 attempt；解冻未确认 → 拒绝本次重付（46023，防双冻结） |
| FREEZE 不存在 / FAILED / PROCESSING | 未确认冻结：直接新建 attempt（Account 侧同键接管自愈） |

UNKNOWN 期间**不解冻**（避免「解冻后通道实际已核销」的双花）；冻结资金在途由账户侧
`account_freeze` 在途记录兜底，可通过平台侧排查。

### 10.3 repay 前置收敛

`repayPayment`（余额通道）在新建 attempt 前对最新 attempt（ACCOUNT + UNKNOWN）执行
10.2 矩阵：已核销 → 查询确认成功并直接返回该 attempt 信息（不再新建）；
仅冻结 → 先解冻；否则新建。收敛确认成功走独立事务 `confirmExecuteTx`
（UNKNOWN → SUCCESS 状态机），与常规执行共用 payment 行锁串行化。

### 10.4 余额退款

退款通道按原支付成功 attempt 的 providerType 判定（无回执时按 `paymentMethod=BALANCE` 兜底）：
`ACCOUNT` 通道无外部资金动作，`refund` 直接返回成功（providerTransactionNo = refundNo），
账户侧入账由 `REFUND_RESULT` 事件驱动（account-service 消费 `pay-order-refund-result`，
`providerType=ACCOUNT && refundStatus=2` 才入账，`REFUND:{refundNo}` 幂等）。
退款目标账户 = `payment_attempt.provider_account_ref`（支付成功时回填的 accountId）。
