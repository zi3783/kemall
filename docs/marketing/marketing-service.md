# marketing-service 模块说明

营销服务，提供活动、优惠券、营销试算与权益锁定的完整能力，按 DDD 子域组织代码。

## 1. 基本信息

| 项目 | 值 |
|---|---|
| 应用名 | marketing-service |
| 程序模块 | `marketing-server` |
| 对外契约模块 | `marketing-api` |
| HTTP 端口 | 8094 |
| Dubbo 端口 | 20886 |
| 数据库 | `marketing_db` |
| Kafka 消费组 | `marketing-service` |
| 错误码段 | 60000（`ErrorCodeSegment.MARKETING`） |
| 逻辑删除 | 不使用（所有业务表无 `deleted` 列，已关闭 MyBatis-Plus 全局逻辑删除） |
| 金额单位 | `BIGINT`，最小货币单位（分）；折扣率 `int` 万分比 |

### 启动顺序

1. 执行 `marketing-service/sql/marketing_db.sql`（建库建表）
2. 执行 `marketing-service/sql/marketing_tcc_fence_log.sql`（Seata TCC fence 表，TCC 分支必需）
3. 启动 Nacos、MySQL、Redis、Kafka、Seata Server
4. 启动本服务

## 2. 子域划分

| 子域 | 包路径 | 职责 |
|---|---|---|
| 活动 | `activity` | 活动生命周期、规则版本、适用范围 |
| 优惠券 | `coupon` | 券模板、用户券领取/查询/撤销/过期 |
| 营销计算 | `calculation` | 试算、优惠计算、快照落库 |
| 权益使用 | `usage` | TCC 锁定、使用记录、核销、释放 |
| 消息 | `outbox` | 领域事件本地消息表 |

每个子域均遵循 `domain / application / infrastructure / controller` 四层，`domain/service` 为无状态纯逻辑，不依赖 DB 与 RPC。

## 3. 状态机

### 3.1 活动状态（`marketing_activity.status`）

| 值 | 名称 | 说明 |
|---|---|---|
| 0 | DRAFT | 草稿，可编辑基础信息与规则 |
| 1 | PENDING | 已发布未开始 |
| 2 | ACTIVE | 进行中（营销计算只识别该状态） |
| 3 | PAUSED | 已暂停 |
| 4 | ENDED | 已结束（终态） |
| 5 | CANCELED | 已取消（终态） |

```
DRAFT --发布--> PENDING(now<startAt) / ACTIVE(now>=startAt)
PENDING/ACTIVE --暂停--> PAUSED --恢复--> PENDING / ACTIVE
PENDING/ACTIVE/PAUSED --结束--> ENDED
DRAFT/PENDING/ACTIVE/PAUSED --取消--> CANCELED
```

### 3.2 活动规则版本（`activity_version.status`）

| 值 | 名称 |
|---|---|
| 0 | DRAFT |
| 1 | PUBLISHED |
| 2 | RETIRED |

- 同一活动同时只允许一个 DRAFT 版本
- 已发布版本数据**不可变**；修改规则必须新建版本
- 活动未发布：`POST /rules` 直接覆盖当前 DRAFT 版本规则
- 活动已发布：`POST /rules` 自动新建 `rule_version+1` 的 DRAFT 版本后再覆盖（可 `copyFromVersion` 复制旧规则）
- 目的：订单创建时锁定 `rule_version`，后续改动不影响已下单订单的结算口径

### 3.3 优惠券模板状态（`coupon_template.status`）

| 值 | 名称 | 说明 |
|---|---|---|
| 0 | DRAFT | 仅可编辑 |
| 1 | ACTIVE | 已上架，可领取 |
| 2 | PAUSED | 已下架 |
| 3 | ENDED | 已结束（终态） |
| 4 | CANCELED | 已取消（终态） |

```
DRAFT --上架--> ACTIVE --下架--> PAUSED --上架--> ACTIVE
DRAFT/ACTIVE/PAUSED --结束--> ENDED
DRAFT/ACTIVE/PAUSED --取消--> CANCELED
```

### 3.4 用户优惠券状态（`user_coupon.status`）

| 值 | 名称 | 关键字段约束 |
|---|---|---|
| 0 | UNUSED | 锁定字段必须为空 |
| 1 | LOCKED | `locked_order_no` / `locked_at` / `lock_expired_at` 必填 |
| 2 | USED | `used_order_no` / `used_at` 必填，锁定字段清空 |
| 3 | EXPIRED | 终态 |
| 4 | REVOKED | 终态，`revoked_at` 必填 |

```
0 --TCC Try 锁定--> 1 --支付成功核销--> 2
1 --TCC Cancel / 取消释放--> 0
0/1 --超时--> 3（写入 coupon_operation + coupon_use_log(EXPIRE)）
0/1 --店铺撤销--> 4
```

### 3.5 营销计算快照状态（`promotion_calculation.calculation_status`）

| 值 | 名称 | 说明 |
|---|---|---|
| 0 | PREVIEW | 试算，有效期 10 分钟 |
| 1 | RESERVED | 已锁定（TCC Try 完成） |
| 2 | CONFIRMED | 已核销（订单组内权益全部确认） |
| 3 | INVALID | 已失效（Cancel / 订单取消） |

### 3.6 权益使用记录状态（`promotion_usage.status`）

| 值 | 名称 | 时间字段约束 |
|---|---|---|
| 1 | LOCKED | `locked_at` 必填，`confirmed_at`/`released_at` 为空 |
| 2 | CONFIRMED | `locked_at`+`confirmed_at` 必填，`released_at` 为空 |
| 3 | RELEASED | `locked_at`+`released_at` 必填，`confirmed_at` 为空 |

```
1 --支付成功--> 2
1 --取消/超时--> 3
```

## 4. 核心流程

### 4.1 结算试算（trade 结算接口 → 试算）

```
Trade 结算接口 POST /v1/trace/orders/settlement --Dubbo(CalculationRpcService.calculate)--> marketing
  0. Trade 侧已生成订单组号与每店铺子订单号（营销 Confirm 按快照订单号落 usage，必须与真实订单号一致）
  1. 活动候选批量预加载（status=ACTIVE、时间生效、rule_version>0）
  2. 逐子订单择优活动（店铺活动 > 租户活动 > priority 升序 > 优惠额降序）
  3. 校验并计算优惠券（订单组级计算一次，再按命中金额分摊）
  4. 叠加裁决（双方 stackable 才叠加，否则取较大者）
  5. 生成快照（含 usages 预计算块）+ 落 promotion_calculation(status=0, 10 分钟有效)
```

试算不锁定券、不占用活动名额。独立订单的 `order_group_no` 取该订单号。

下单接口**不再试算**，仅通过 `CalculationRpcService.getByCalculationNo` 查询快照并校验后进入 TCC。

### 4.2 下单 → TCC 锁定

```
Trade 全局事务（Seata TCC）
  Try      marketing.MarketingBenefitTccAction.tryLock
             a. 快照 FOR UPDATE，校验 0 态、未过期、订单组一致
             b. 按券 ID 升序 user_coupon 0→1（条件更新）
             c. 快照 0→1
  Confirm  marketing.MarketingBenefitTccAction.confirmBenefit
             a. 按快照 usages 单条 SQL 批量插入 promotion_usage(status=1)
             b. 快照保持 1（在此不推进，避免与核销语义混淆）
  Cancel   marketing.MarketingBenefitTccAction.cancelBenefit
             a. 按 locked_order_no 查已锁定券，升序 1→0
             b. usage 1→3、快照 0/1→3
```

空回滚、悬挂、二阶段重试幂等由 Seata fence（`tcc_fence_log`）保证，业务侧不自维护并发防护。

锁定有效期 60 分钟（明显大于交易支付超时 30 分钟），避免锁定过期兜底任务与支付成功竞态；孤儿锁由 4.7 兜底释放。

### 4.3 支付成功 → 核销

```
Kafka topic: trade-order-paid（trade-service Outbox 投递）
  1. usage 按 order_no 条件更新 1→2
  2. 对应券 1→2（清空锁定字段，写 used_order_no/used_at）
  3. 订单组内 usage 全部为 2 时，快照 1→2
```

### 4.4 订单取消 → 释放

```
Kafka topic: trade-order-cancelled（trade-service 在 未支付关单 / 无退款取消 / 退款完成取消 三处终态事务内投递）
载荷：tenantId / shopId / orderId / orderNo / orderGroupNo / reason

  按 orderNo 优先（精确到子订单）：
  1. usage 仅释放该 order_no 的记录 1→3
  2. 对涉及的券：countActiveByCoupon(status IN (1,2)) == 0 时才 1→0，否则保留锁定
  3. 快照状态收敛：组内全部确认 → 1→2；组内无锁定记录 → 0/1→3；否则保持 1
  载荷无 orderNo 时（整组取消）：按 locked_order_no 解锁全部锁定券 + 组内 usage 全量释放
```

订单组内单个子订单取消只释放自身权益，不会误放其他子订单仍在使用的券。

### 4.5 领券

```
1. Idempotency-Key 强制校验
2. 幂等预检（tenant_id + receive_request_id）
3. Redisson 锁 marketing:coupon:receive:{tenantId}:{templateId}:{userId}（wait 3s / lease 10s）
4. 事务内：模板快照判定 → 每人限领校验 → 原子扣库存 → 计算有效期 → 插 user_coupon → 写 outbox
5. 事务提交后释放锁（事务逻辑位于独立 Bean，避免同类自调用失效）
```

### 4.6 过期扫描

- Redisson 锁 `marketing:coupon:expire:sweep` 多实例互斥，60 秒一轮
- 主键游标分批 100 条，**每张券独立事务**，单条失败不影响其余
- `0/1 → 3`，清空锁定字段，写 `coupon_operation` + `coupon_use_log(action=EXPIRE)`

### 4.7 锁定超时兜底（孤儿锁释放）

- Redisson 锁 `marketing:coupon:lock-expire:sweep` 多实例互斥，60 秒一轮（首轮延迟 45s）
- 游标扫描 `status=1 AND lock_expired_at <= now`，分批 100 条，每张券独立事务
- 处理链路：按锁定订单组号释放残留锁定 usage → 快照状态收敛 → 券 1→0 + 审计日志
- 覆盖场景：TCC Confirm 已锁定但订单长期未支付、`trade-order-cancelled` 事件丢失、取消补偿未执行

## 5. 接口清单

### 5.1 活动（`/v1/marketing/shop/activities`）

权限码 `marketing:tenant:activity:*` / `marketing:shop:activity:*`

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `` | 创建活动（同时创建 v1 DRAFT 版本） |
| PUT | `/{activityNo}` | 编辑基础信息（仅 DRAFT） |
| POST | `/{activityNo}/rules` | 保存规则（自动判定覆盖或新建版本） |
| POST | `/{activityNo}/rules/{ruleId}/scopes` | 保存规则适用范围 |
| GET | `/{activityNo}/preview` | 规则预览校验 |
| POST | `/{activityNo}/publish` | 发布当前 DRAFT 版本 |
| POST | `/{activityNo}/pause` | 暂停 |
| POST | `/{activityNo}/resume` | 恢复 |
| POST | `/{activityNo}/end` | 结束 |
| POST | `/{activityNo}/cancel` | 取消 |
| GET | `` | 分页列表 |
| GET | `/{activityNo}` | 详情（含发布版本规则与范围） |

### 5.2 优惠券模板（`/v1/marketing/shop/coupons/templates`）

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `` | 创建模板（DRAFT） |
| PUT | `/{templateNo}` | 编辑（仅 DRAFT） |
| POST | `/{templateNo}/scopes` | 配置适用范围（全量覆盖） |
| POST | `/{templateNo}/enable` | 上架 |
| POST | `/{templateNo}/disable` | 下架 |
| POST | `/{templateNo}/end` | 结束 |
| POST | `/{templateNo}/cancel` | 取消 |
| GET | `` | 分页列表 |
| GET | `/{templateNo}` | 详情 |

### 5.3 消费者领券（`/v1/marketing/consumer/coupons`）

租户/店铺/用户上下文由 `UserContext.requiredConsumerSpace()` + `LoginUser` 获取，不接受调用方传入。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/available` | 当前店铺可领取券（含剩余库存、已领数量、剩余额度） |
| POST | `/receive` | 领取（`Idempotency-Key` 必填，单次 1 张） |
| GET | `` | 我的券列表 |
| GET | `/{couponCode}` | 我的券详情 |

### 5.4 消费者试算（`/v1/marketing/consumer/calculations`）

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `` | 执行试算 |
| GET | `/{calculationNo}` | 查询试算结果（仅本人） |

### 5.5 店铺撤销券实例

| 方法 | 路径 | 权限码 |
|---|---|---|
| POST | `/v1/marketing/shop/coupons/instances/{couponCode}/revoke` | `marketing:{tenant|shop}:coupon:revoke` |

### 5.6 Dubbo RPC

| 接口 | 方法 | 调用方 |
|---|---|---|
| `CalculationRpcService` | `calculate` / `getByCalculationNo` | cart-service（结算预览） |
| `MarketingBenefitTccAction` | `tryLock` / `confirmBenefit` / `cancelBenefit` | trade-service（TCC 分支） |

身份统一通过 Dubbo attachment 透传 JWT，Provider 侧重建安全上下文，不信任入参。

## 6. Kafka 事件

| 方向 | 主题 | 说明 |
|---|---|---|
| 消费 | `trade-order-paid` | 支付成功核销 |
| 消费 | `trade-order-cancelled` | 订单取消释放 |
| 生产 | `COUPON_RECEIVED` / `COUPON_LOCKED` / `COUPON_USED` / `COUPON_RELEASED` / `COUPON_REVOKED` / `COUPON_EXPIRED` | 写 outbox_message，投递能力随 Outbox 阶段接入 |

消费采用手动 ack：业务拒绝 ack + 日志，基础设施异常不 ack 触发重投。

## 7. 错误码

统一 60000 段，按子域内部分配：

| 段位 | 范围 |
|---|---|
| 6001x | 活动 |
| 6002x | 版本 / 规则 / 范围 |
| 6003x | 优惠券模板 |
| 6004x | 用户券领取 |
| 6005x | 用户券操作（撤销 / 过期 / 幂等键） |
| 6006x | 营销计算（含 60064 入参不合法） |
| 6007x | 权益使用 / TCC |
| 6008x | Outbox |

错误信息统一携带字段级明细（如 `couponCode` / `templateNo` / `orderNo` / `thresholdAmount` / `matchedAmount`），便于前端精确提示。

## 8. 并发与一致性约束

| 场景 | 方案 |
|---|---|
| 领券每人限领 | Redisson 细粒度锁 `(tenantId, templateId, userId)` |
| 模板库存扣减 | 原子条件 `UPDATE ... WHERE issued_count < total_count AND status=1 AND 窗口内` |
| 券状态迁移 | 条件更新 `WHERE status=?`，影响行数 0 视为并发冲突 |
| 活动发布 | 单事务内固定加锁顺序 `marketing_activity → activity_version` |
| TCC Try | 快照行锁 → 券按 ID 升序锁定 |
| 取消激活释放 | 先锁 usage（子订单维度）再按券 ID 升序解锁，券无有效 usage 才解锁 |
| 多记录写 | 统一按主键升序，防死锁 |
| 定时任务 | Redisson 分布式锁，禁止 `synchronized` |

## 9. 测试数据准备

按顺序执行：

| 步骤 | 脚本 | 说明 |
|---|---|---|
| 1 | `iam-service/sql/permission_test_data.sql` | 租户 9101/9102/9103、店铺 9201~9204、测试账号、**营销权限码 9750~9767** 及角色授权 10312~10389 |
| 2 | `marketing-service/sql/marketing_db.sql` | 业务表结构 |
| 3 | `marketing-service/sql/marketing_tcc_fence_log.sql` | Seata TCC fence 表 |
| 4 | `marketing-service/sql/marketing_test_data.sql` | 6 个活动（含多版本、草稿、待开始、已结束）、6 个券模板（含下架、售罄、租户券）、6 张用户券（未用/锁定/已用/过期/撤销）、2 个计算快照、3 条权益使用记录 |

账号与权限预期：

| 账号 | 空间 | marketing 权限 |
|---|---|---|
| alpha_tenant_admin | 租户 9101 / 店铺 9201 | 活动 + 优惠券 全部（tenant + shop） |
| alpha_tenant_operator | 租户 9101 | 仅查询 |
| alpha_shop_mgr | 店铺 9201 | 店铺范围全部 |
| alpha_shop_reader | 店铺 9201 | 仅查询 |
| beta_tenant_admin | 租户 9102 | 全部，但数据仅限 9102 |
| customer_only / customer_dual | 消费侧 | C 端领券与试算 |

业务用例见 [marketing-test-cases.md](./marketing-test-cases.md)。
