# 账户服务（account-service）

## 1. 职责与端口

account-service 是独立账户域服务：账户开户（消费者 / 店铺 / 租户 / 平台四类主体）、
账户查询与余额查询、账户状态管理（冻结 / 解冻 / 关闭）、不可变资金账本与流水查询、
资金命令幂等裁决、账户事件 Outbox 投递与失败排查。服务不直接对接支付通道，
余额变动由后续资金命令接口（入金 / 出金 / 冻结 / 核销 / 解冻 / 退款 / 手工调整）驱动，
本阶段交付账户主体能力与资金基础设施（幂等门闩、账本写入器、事件投递）。

| 项 | 值 |
| --- | --- |
| HTTP 端口 | 8091 |
| Dubbo 端口 | 20885（Provider：资金命令 RPC，pay 服务余额支付通道调用） |
| 应用名 | `account-service` |
| 数据库 | `account_db`（`account-service/sql/account_db.sql`，测试数据 `account_test_data.sql`） |
| Kafka group | `account-service`（Outbox 投递账户事件 + 消费 `pay-order-refund-result` 余额退款入账） |
| 错误码段 | 53000（5301x 账户 / 5302x 幂等 / 5303x 交易 / 5304x 冻结 / 5305x 调整 / 5306x Outbox） |
| 模块 | `account-api`（资金命令 RPC 契约与 DTO，供 pay-service 引用）、`account-server`（实现） |
| 依赖中间件 | MySQL、Redis（Redisson 分布式锁 + 幂等键）、Kafka（事件投递与消费）、Nacos（注册中心 + Dubbo） |

代码分层：`account/domain`（账户聚合、状态机、金额值对象、仓储端口）→ `account/application`
（开户、查询、状态管理、流水查询应用服务 + `AccountOperationGate` / `LedgerWriter` /
`RequestHashes` / `IdempotencyKeys`）→ `account/infrastructure`（PO / Mapper / 仓储实现）→
`account/controller`（HTTP 接口）→ `outbox`（事件写入、投递、重试、排查）。

所有表**没有 `deleted` 列**，不配置逻辑删除。

## 2. 数据模型

| 表 | 说明 |
| --- | --- |
| `account` | 账户主表：归属（tenant/shop/owner_type/owner_id/account_type/currency）唯一；余额三字段恒满足 `total = available + frozen` 且非负 |
| `account_operation` | 资金命令幂等记录：`uk(tenant, shop, account, operation_type, idempotency_key)` + `request_hash` |
| `account_transaction` | 资金交易：金额恒 &gt; 0，方向由 `transaction_type` 表达；`uk_business_event` 支持业务事件级幂等 |
| `account_freeze` | 冻结记录：V1 全额核销 / 全额解冻；冻结/核销/解冻交易号各自唯一 |
| `account_ledger` | 不可变账本：一笔交易一条记录（`sequence_no=1`），记录余额快照，只追加 |
| `account_adjustment` | 手工调整单：申请人与审批人必须不同，状态与审批/执行时间严格对应 |
| `outbox_message` | 事务消息表：`uk_event_id`、`status + next_retry_at` 投递扫描、`aggregate_version` 排序去重 |

### 2.1 账户状态机 `account.status`

| status | 含义 | 资金能力 |
| --- | --- | --- |
| 1 | 正常 ACTIVE | 允许入金（充值 / 退款）与出金（扣款 / 冻结） |
| 2 | 冻结 FROZEN | 禁止出金；仍允许入金 |
| 3 | 已关闭 CLOSED | 终态，禁止一切资金变动 |

合法迁移：`1 → 2`（冻结）、`2 → 1`（解冻）、`1/2 → 3`（关闭）。关闭要求
`available_balance = frozen_balance = 0`（否则 53010）。重复迁移（如对已冻结账户再冻结）
返回 53012。

### 2.2 余额与账本不变式

- 余额类字段（available / frozen / total / total_income / total_expense）恒 `>= 0`，
  且 `total = available + frozen`：应用 `assertBalanceInvariant()` + 数据库 CHECK 双保险。
- 发生额（交易金额 / 冻结金额 / 调整金额）恒 `> 0`，方向由类型表达，不用正负号。
- 金额一律 `BIGINT` 最小货币单位（分），运算走 `Math.addExact` 语义，溢出即失败。
- 账本增量允许正负，且 `total_delta = available_delta + frozen_delta`。

| 交易类型 | 语义 | 可用增量 | 冻结增量 |
| --- | --- | --- | --- |
| 1 CREDIT | 入金 | `+amount` | 0 |
| 2 DEBIT | 出金 | `-amount` | 0 |
| 3 FREEZE | 冻结 | `-amount` | `+amount` |
| 4 CAPTURE_FROZEN | 核销冻结 | 0 | `-amount` |
| 5 RELEASE_FROZEN | 解冻 | `+amount` | `-amount` |
| 6 REFUND_CREDIT | 退款入账 | `+amount` | 0 |
| 7 ADJUSTMENT | 手工调整 | 按方向 | 0 |

## 3. 幂等设计

### 3.1 开户幂等（无幂等键）

开户不需要 `Idempotency-Key`：`uk_account_owner(tenant, shop, owner_type, owner_id,
account_type, currency)` 即天然幂等键。先按键查询，命中直接返回已有账户；并发插入由唯一键
兜底，冲突后回查返回赢家账户（回查仍为空则 53020）。

### 3.2 资金命令幂等（`AccountOperationGate`）

作用域 `uk(tenant, shop, account, operation_type, idempotency_key)`，`Idempotency-Key`
请求头必填、长度 ≤ 128；`request_hash` 为决定命令语义字段按固定顺序拼接后的 SHA-256。

| 现存记录 | 裁决 | 行为 |
| --- | --- | --- |
| 同键同参 + 成功 | REPLAY | 直接返回 `result_payload` 中的首次结果 |
| 同键同参 + 处理中，且 `created_at` 早于接管阈值 | RETRY | 原子刷新 `created_at` 认领后继续执行 |
| 同键同参 + 处理中，仍在阈值内 | 拒绝 | 53023 处理中 |
| 同键同参 + 明确失败 | RETRY | 立即重新认领执行 |
| 同键异参 | 拒绝 | 53022 幂等冲突 |
| 无记录 | PROCEED | 写入处理中占位（REQUIRES_NEW 独立提交） |

`account_operation` 无租约列：处理中记录的 `created_at` 即最近一次认领时间，
接管时刷新为当前时间；`tryTakeover` 条件更新保证并发接管只有一个请求成功。
崩溃遗留最长等待 `account.operation.takeover-after-seconds`（默认 60s）后可被接管。

结论写入：`markSuccess` 随业务事务提交（避免「幂等成功但账未落」的中间态）；
`markFailed` 用 REQUIRES_NEW 独立落结论，且仅 `处理中 → 失败`，绝不覆盖并发赢家已写入的
成功结论（保证该键后续可 REPLAY 而非永久失败循环）。

### 3.3 资金命令统一管线

充值 / 扣款 / 冻结 / 核销 / 解冻 / 退款 / 调账执行共用一条管线（同一本地事务）：

```
归属强校验（AccountOwnershipGuard）→ 幂等裁决（gate.prepare，REQUIRES_NEW 占位）
→ 行锁读账户 → 领域校验（状态 / 余额 / 币种）
→ 业务事件幂等回查（uk_business_event，重试自愈）
→ 余额条件更新（状态限定 + 余额守卫 + version，禁止负余额）
→ 交易落库（uk_business_event 兜底）→ 账本追加 → gate.markSuccess（同事务）
→ ACCOUNT_BALANCE_CHANGED 事件；失败 → gate.markFailed（REQUIRES_NEW）
```

- 成功结论的 `result_payload` 为命令响应快照（`FundCommandResp`），REPLAY 直接反序列化返回。
- 冻结命令同事务落 `account_freeze`（uk_business_freeze，同业务单唯一在途冻结，
  冻结号 `FRZ + 冻结交易 ID`）；核销 / 解冻按 uk_business_freeze 行锁定位冻结记录，
  **V1 全额口径**（金额取冻结记录金额），终态复用拒绝（53041）。
- 调账执行幂等三重兜底：调整单行锁 + 状态机（APPROVED → EXECUTED，已执行幂等返回）+
  uk_business_event（ADJUSTMENT + adjustmentNo + 交易类型 7）+ uk_adjustment_transaction。

### 3.4 业务事件幂等（B7：不建 Inbox 表）

- 同一业务事件重复到达：`uk_business_event(tenant, shop, account, business_type,
  business_event_no, transaction_type)` 保证只记一次账；重复到达时按该键回查既有交易并直接返回，
  不再改余额。
- 命令级重复到达：`account_operation` 的同键重放（见 3.2）。
- 乱序：事件携带 `aggregate_version`（= 余额变动后的账户 `version`），消费端与账户当前
  `version` 比较，小于等于当前版本的事件视为旧事件丢弃；同一账户的余额以最新版本为准。
- 投递为 at-least-once（Outbox 崩溃窗口可能重发），因此下游必须按 `event_id` /
  `business_event_no` 去重。

## 4. 接口清单

错误响应统一 `Result`，`code` 为 53000 段错误码。

### 4.1 消费者端 `/v1/account/consumer/accounts`

消费者访问令牌**不携带租户上下文**：`tenantId` 由调用方以查询参数传入并校验 `> 0`
（否则 40001）；归属固定 `ownerType=USER`、`ownerId=userId`、`shopId=0`，详情与流水强校验归属，
越权按「账户不存在」（53011）处理。

| 方法 | 路径 | 参数 | 说明 |
| --- | --- | --- | --- |
| POST | `` | `tenantId`、body `{accountType, currency}` | 开立我的账户（已存在则幂等返回） |
| GET | `` | `tenantId`、`accountType`/`status`/`page`/`size` | 我的账户分页 |
| GET | `/{accountId}` | `tenantId` | 详情（含可用 / 冻结 / 总额、累计收支） |
| GET | `/{accountId}/transactions` | `tenantId`、`page`/`size` | 我的账户流水（发生时间倒序） |

### 4.2 店铺端 `/v1/account/shop/accounts`（强制店铺工作空间）

作用域固定取 `tenantId + shopId`。开户支持店铺账户（`ownerType=2`，`ownerId=shopId`）
与店铺内用户账户（`ownerType=1`，须传 `ownerId`）。

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| POST | `` | `account:shop:account:open` | 开户（幂等） |
| GET | `` | `account:shop:account:query` | 店铺账户分页（`ownerType`/`ownerId`/`accountType`/`status`） |
| GET | `/{accountId}` | `account:shop:account:query` | 详情 |
| GET | `/no/{accountNo}` | `account:shop:account:query` | 按账户号查询 |
| POST | `/{accountId}/freeze` | `account:shop:account:manage` | 冻结（正常 → 冻结） |
| POST | `/{accountId}/unfreeze` | `account:shop:account:manage` | 解冻（冻结 → 正常） |
| POST | `/{accountId}/close` | `account:shop:account:manage` | 关闭（终态，余额须为零） |
| GET | `/{accountId}/transactions` | `account:shop:account:query` | 账户流水分页 |
| GET | `/{accountId}/ledger` | `account:shop:account:query` | 账户账本分页（余额快照） |
| GET | `/transactions/{transactionNo}` | `account:shop:account:query` | 按交易号查流水 |
| GET | `/transactions/by-business` | `account:shop:account:query` | 按 `businessType` + `businessNo` 反查流水（≤ 100 条） |

### 4.3 租户端 `/v1/account/tenant/accounts`（强制租户工作空间）

作用域固定 `tenantId` + `shopId=0`，归属固定 `ownerType=TENANT`、`ownerId=tenantId`。

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| POST | `` | `account:tenant:account:open` | 开立租户账户（幂等） |
| GET | `` | `account:tenant:account:query` | 租户维度账户分页 |
| GET | `/{accountId}` | `account:tenant:account:query` | 详情 |
| POST | `/{accountId}/freeze` / `/unfreeze` / `/close` | `account:tenant:account:manage` | 状态管理 |

### 4.4 平台端 `/v1/account/platform/accounts`

平台账户固定 `tenantId=0`、`shopId=0`、`ownerType=PLATFORM`、`ownerId=0`；列表可跨租户，
详情与状态管理须显式传目标账户的 `tenantId`（`shopId` 默认 0）。

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| POST | `` | `account:platform:account:open` | 开立平台账户（幂等） |
| GET | `` | `account:platform:account:query` | 跨租户账户分页（`tenantId`/`shopId`/`ownerType`/`ownerId`/`accountType`/`status`） |
| GET | `/{accountId}` | `account:platform:account:query` | 详情（`tenantId`、`shopId`） |
| POST | `/{accountId}/freeze` / `/unfreeze` / `/close` | `account:platform:account:manage` | 状态管理 |
| GET | `/{accountId}/transactions` | `account:platform:account:query` | 流水分页 |
| GET | `/{accountId}/ledger` | `account:platform:account:query` | 账本分页 |

### 4.5 平台 Outbox 排查 `/v1/account/platform/outbox`

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| GET | `/failed` | `account:platform:outbox:query` | 投递失败消息分页（id 倒序） |
| POST | `/{id}/retry` | `account:platform:outbox:retry` | 人工重投（失败 → 待投递并立即投递） |

### 4.6 资金命令与调账

所有资金命令要求 `Idempotency-Key` 请求头 + 请求体携带 `businessNo` / `businessEventNo`
（业务事件幂等键）；金额为最小货币单位，币种必须与账户一致。作用域与归属规则见第 8 节。

| 端 | 方法与路径 | 说明 |
| --- | --- | --- |
| 消费者 | `POST /v1/account/consumer/accounts/{accountId}/recharge` | 充值（tenantId 传参仅作定位键，归属强校验） |
| 消费者 | `GET .../{accountId}/operations/{idempotencyKey}` | 按幂等键查操作结果（只读，含 result_payload 快照） |
| 店铺 | `POST /v1/account/shop/accounts/{accountId}/debit` | 余额扣款（仅正常账户，禁止负余额） |
| 店铺 | `POST .../{accountId}/freeze` | 余额冻结（同业务单唯一在途冻结，返回冻结号） |
| 店铺 | `POST .../{accountId}/freeze/capture` | 冻结核销（V1 全额） |
| 店铺 | `POST .../{accountId}/freeze/release` | 冻结解冻（V1 全额） |
| 店铺 | `POST .../{accountId}/refund` | 退款入账（每笔退款独立 businessEventNo） |
| 店铺 | `POST .../{accountId}/adjustments` · `GET .../{accountId}/adjustments` | 调账申请 / 列表 |
| 店铺 | `GET .../{accountId}/operations/{idempotencyKey}` | 操作结果查询 |
| 租户 | `POST/GET /v1/account/tenant/accounts/{accountId}/adjustments` | 调账申请 / 列表 |
| 平台 | `POST /v1/account/platform/accounts/{accountId}/recharge|debit|freeze|refund|freeze/capture|freeze/release` | 全量命令（tenantId/shopId 显式传参） |
| 平台 | `POST /v1/account/platform/accounts/adjustments/{adjustmentId}/approve` | 调账审批（通过/拒绝，申请人≠审批人） |
| 平台 | `POST /v1/account/platform/accounts/adjustments/{adjustmentId}/execute` | 调账执行（已执行幂等返回） |
| 平台 | `GET .../{accountId}/operations/{idempotencyKey}` · `GET .../{accountId}/adjustments` | 结果查询 / 调整单列表 |

权限码：店铺命令 `account:shop:account:manage` / 查询 `account:shop:account:query` /
调账申请 `account:shop:adjustment:apply`；平台命令 `account:platform:account:manage` /
调账审批 `account:platform:adjustment:approve` / 执行 `account:platform:adjustment:execute`；
租户调账申请 `account:tenant:adjustment:apply`。

## 5. 事件与 Outbox

### 5.1 事件

| 事件类型 | Topic | 触发 | aggregate_version |
| --- | --- | --- | --- |
| `ACCOUNT_OPENED` | `account-opened` | 开户成功（与账户同事务） | 0 |
| `ACCOUNT_STATUS_CHANGED` | `account-status-changed` | 冻结 / 解冻 / 关闭 | 变更后的账户版本 |
| `ACCOUNT_BALANCE_CHANGED` | `account-balance-changed` | 充值 / 扣款 / 冻结 / 核销 / 解冻 / 退款 / 调账执行 | 变动后的账户版本 |

事件 ID：`ACCOUNT-OPENED:{accountNo}`、`ACCOUNT-STATUS-CHANGED:{accountNo}:{version}`、
`ACCOUNT-BALANCE-CHANGED:{transactionNo}`，`uk_event_id` 兜底防重复写入。载荷字段：账户标识与
归属、`accountType`、`currency`、`status`、`availableBalance`、`frozenBalance`、`totalBalance`、
`version`；余额变更事件额外包含 `transactionId`、`transactionNo`、`transactionType`、`amount`、
业务单号与事件号、`availableDelta` / `frozenDelta` / `totalDelta`；状态变更额外包含
`fromStatus`、`toStatus`、`operatorId`、`occurredAt`。

账户状态审计不落独立审计表：事件（`ACCOUNT_STATUS_CHANGED`）即对外审计流水，
应用侧同步输出 `[ACCOUNT][AUDIT]` 操作日志（操作人、前后状态、版本）。

### 5.2 投递

- 业务写入与 outbox 同库同事务提交；事务提交后 `OutboxImmediateTrigger` 立即投递
  （回滚不投递），定时任务（默认 30s）兜底补扫。
- 多实例互斥：`outbox_message` 无租约列，定时任务与立即投递共享 Redisson 锁
  `account:job:outbox-dispatch`，同一时刻只有一个派发者；发送为 at-least-once。
- 失败重试：`retry_count + 1`，指数退避 `base × 2^(n-1)`（默认 10s 起，上限 300s，
  由 `account.outbox.retry-base-seconds` / `retry-max-seconds` 控制）；达到
  `account.outbox.max-retry`（默认 8）置为投递失败（status=2）并输出告警日志。
- 失败消息数量 ≥ `account.outbox.failed-alert-threshold`（默认 10）时定时任务输出
  `[ACCOUNT][OUTBOX][ALERT]` 告警；人工重投接口把消息重置为待投递并立即投递。

### 5.3 关键配置

```yaml
account:
  operation:
    takeover-after-seconds: 60
  outbox:
    dispatch-interval-millis: 30000
    batch-size: 100
    immediate-dispatch-enabled: true
    max-retry: 8
    retry-base-seconds: 10
    retry-max-seconds: 300
    failed-alert-threshold: 10
```

## 6. 错误码（53000 段）

| 错误码 | 消息 | HTTP | 场景 |
| --- | --- | --- | --- |
| 53010 | 账户可用余额或冻结金额不为零，不允许关闭 | 409 | 关闭账户校验 |
| 53011 | 账户不存在 | 404 | 查询 / 详情越权（消费者按不存在处理） |
| 53012 | 账户当前状态不允许该操作 | 409 | 非法状态迁移 |
| 53013 | 账户归属类型不合法 | 400 | `ownerType` 非法或 `ownerId` 缺失 |
| 53014 | 账户类型不合法 | 400 | `accountType` 非法 |
| 53015 | 币种不合法 | 400 | 非 ISO 4217 三位大写或跨币种运算 |
| 53016 | 金额不合法 | 400 | 非正发生额 / 负余额 |
| 53017 | 账户可用余额不足 | 409 | 出金 / 冻结余额不足 |
| 53018 | 账户余额守恒校验失败 | 500 | 余额或账本不变式被破坏 |
| 53019 | 账户已被并发修改，请重试 | 409 | 乐观锁版本冲突 |
| 53020 | 开户并发冲突，请重试 | 409 | 唯一键冲突且回查不到账户 |
| 53021 | 资金操作状态不合法 | 409 | 幂等记录状态非法 |
| 53022 | 幂等键重复但请求参数不一致 | 409 | 同键异参 |
| 53023 | 相同幂等键的请求正在处理中 | 409 | 处理中或接管竞争失败 |
| 53024 | 缺少幂等键（Idempotency-Key） | 400 | 请求头缺失 |
| 53025 | 幂等键不合法（长度须 ≤ 128） | 400 | 请求头超长 |
| 53026 | 账户冻结余额不足 | 409 | 核销 / 解冻 |
| 53027 | 冻结记录不存在 | 404 | 核销 / 解冻定位失败 |
| 53028 | 缺少业务单号或业务事件号 | 400 | 资金命令 |
| 53029 | 资金操作记录不存在 | 404 | 结果查询 |
| 53030 | RPC 调用缺少认证上下文 | 401 | Dubbo 调用令牌未透传 / 已失效（以异常抛出，调用方按结果未知收敛） |
| 53031 / 53032 | 交易类型 / 状态不合法 | 400 | 编解码失败 |
| 53041 | 冻结记录当前状态不允许该操作 | 409 | 终态冻结记录复用 |
| 53051 / 53052 | 调整方向 / 状态不合法 | 400 / 409 | 手工调整单 |
| 53053 | 调整单不存在 | 404 | 审批 / 执行 |
| 53054 | 调整单审批人不能与申请人相同 | 409 | 审批 |
| 53061 | Outbox 消息状态不合法 | 500 | 状态编解码失败 |
| 53062 | Outbox 消息不存在 | 404 | 重投消息不存在 |
| 53063 | Outbox 消息当前状态不允许重投 | 409 | 非失败消息重投 |
| 53064 | Outbox 事件载荷序列化失败 | 500 | 载荷写入失败 |

## 7. 测试数据

`account-service/sql/account_test_data.sql` 覆盖：四类归属主体账户、正常 / 冻结 / 已关闭状态、
连续三笔余额变动（入金 → 冻结 → 退款入账，余额与账本快照一致）、冻结记录、命令幂等三种结论
（成功 / 处理中超时遗留 / 明确失败）、待审批与已通过的调整单（840002 可直接执行验证
ADJUSTMENT 交易与账本），以及 Outbox 四种状态（已投递 / 到期待投递 / 未到期待投递 /
失败待重投）。第 8 节为余额支付场景（账户 900007）：冻结在途 / 已核销 / 已解冻 / 退款入账
四组样例，幂等键与 pay 侧 `AccountFundGateway` 约定一一对应。脚本可重复执行（先按依赖顺序清理）。

## 8. 信任边界与归属校验

| 输入 | 来源 | 可信性 | 处理 |
| --- | --- | --- | --- |
| userId / memberId / platformMemberId | JWT（网关验签注入） | 可信 | 归属与操作人取此 |
| 店铺/租户/平台工作空间 tenantId+shopId | JWT 工作空间（iam 切换工作空间保证归属） | 可信 | `WorkspaceContexts.requireShop()` / `currentTenant()`，不接受前端传参 |
| 消费者接口的 `tenantId` | 前端传参 | **不可信** | 仅作定位键：账户定位后经 `AccountOwnershipGuard` 强校验归属，不符一律 53011（防枚举）；伪造 tenantId 只能得到 404/空结果 |
| 店铺代消费者开户的 `ownerId` | 前端传参 | **不可信** | 当前接受（零余额无资金风险）；iam 关系落地后切换为归属校验 |

原则：**归属判定以账户本体为准**——定位到账户后强校验归属（消费者：`ownerType=USER` 且
`ownerId == 令牌 userId`；店铺：账户属于令牌 tenant+shop；平台：账户属于显式传入的 tenantId），
所有查询与资金命令先过 `AccountOwnershipGuard` 再进入幂等门闩。开户是唯一无归属锚点的操作
（账户尚不存在），当前依赖「ownerId 强制取令牌 userId」防代开户。

**iam 待办**：消费者为平台级身份（Customer 不绑定租户），iam 当前不存在「消费者 ∈ 租户」
关系。后续 iam 新增消费者-租户关系（入驻商城）+ RPC 查询后，本服务的开户与资金命令
前置校验切换到 iam 关系校验（Redis 短缓存）。

## 9. 归属校验测试要点

- 消费者传伪造 tenantId 查询他人账户 / 充值 → 404（53011），无信息泄露；
- 消费者查自己账户但 tenantId 错误 → 404（账户定位键不匹配）；
- 店铺操作非本店铺账户 → 404（复合键定位 + requireShopScoped）；
- 充值重放：同 Idempotency-Key 同参 → REPLAY 返回首次快照；异参 → 53022；
- 冻结后核销 / 解冻 → freeze 状态机终态拒绝（53041）；同业务单重复冻结 → 幂等返回既有冻结；
- 调账：申请人自审 → 53054；待审批单直接执行 / 已执行单重复执行 → 幂等返回或 53052。

## 10. 余额支付集成（Pay → Account）

pay-service 的余额支付通道（`providerType=ACCOUNT`）经 Dubbo 调用本服务
`AccountFundRpcService`（`account-api` 契约，Provider 实现 `rpc/AccountFundRpcServiceImpl`）。
编排由 Pay 侧驱动，本服务只做单命令：

```
Pay 余额支付                    Account
─────────────────────────────────────────────────────────
① freeze（冻结）               ──▶ FREEZE：可用 → 冻结（同业务单唯一在途冻结）
② captureFreeze（核销）        ──▶ CAPTURE_FROZEN：冻结全额扣减 = 支付成功
   （失败回滚）releaseFreeze   ──▶ RELEASE_FROZEN：冻结退回可用 = 支付失败回滚
③ 退款入账（事件驱动）          ◀── pay-order-refund-result（Kafka）→ REFUND_CREDIT
```

### 10.1 RPC 契约与幂等键

| 命令 | 幂等键（requestNo） | 业务单号（businessNo） | 业务事件号（businessEventNo） |
| --- | --- | --- | --- |
| `freeze` | attempt requestNo（`paymentNo-attemptNo`） | `paymentNo#attemptNo` | = requestNo |
| `captureFreeze` | requestNo + `-CAPTURE` | 同冻结 | `businessNo-CAPTURE`（缺省） |
| `releaseFreeze` | requestNo + `-RELEASE` | 同冻结 | `businessNo-RELEASE`（缺省） |
| `refund` | `REFUND:` + refundNo | refundNo | = refundNo（支持多次部分退款） |

- 结果语义：`FundRpcResult.success=false` 为**业务明确失败**（53000 段 errorCode），调用方可安全放弃；
  Dubbo 调用异常（超时/网络）为**结果未知**，调用方以同一 requestNo 重试或
  `queryOperation(operationType, requestNo)` 收敛（不消耗幂等键）；
- `freeze` 的账户按**调用方令牌 userId** 定位（uk_account_owner：tenant + shop=0 + USER + userId +
  BALANCE + currency）；`capture/release/refund` 按 accountId 定位后仍强校验归属
  （`requireConsumerOwned`），伪造 accountId 一律 53011；
- 令牌经 Dubbo attachment 透传（common-security 的 `kemallTokenPropagation` / 
  `kemallTokenAuthentication` SPI 过滤器），缺失时抛 53030——不映射为业务失败，
  调用方按结果未知收敛，避免认证故障被误判为支付失败。

### 10.2 退款入账事件契约（`pay-order-refund-result`）

`PayRefundResultConsumer`（手动 ack）仅处理 `providerType=ACCOUNT` 且 `refundStatus=2`
（Pay 退款通道已确认成功）的事件，按 `accountId` + `refundNo` 入账：

| 载荷字段 | 说明 |
| --- | --- |
| `refundNo` / `tradeRefundNo` | Pay / Trade 退款单号 |
| `tenantId` / `accountId` | 入账定位（accountId 为 Pay 冻结成功回执，服务间可信） |
| `providerType` / `paymentMethod` | `ACCOUNT` / `BALANCE`（非 ACCOUNT 事件直接 ack 跳过） |
| `refundAmount` / `currency` | 退款金额与币种（须与账户币种一致） |
| `refundStatus` | 仅 2 处理 |

幂等：`businessEventNo=refundNo`（uk_business_event）+ `account_operation` 幂等键
`REFUND:{refundNo}`，重复投递自动重放。失败语义：业务拒绝（不可重试）ack 提交位点；
基础设施失败不 ack 交由容器重投。
