# 售后服务（aftersale-service）

## 1. 职责与端口

aftersale-service 是独立售后域服务：承接消费者售后申请（仅退款 / 退货退款）、店铺审核、
退货包裹与物流轨迹、验收入库、退款编排。售后不执行支付退款，退款经 Trade API 创建退款单
（复用 Trade SKU 维度退款链路），库存经 Inventory 售后入库 RPC（逐明细幂等）。不参与 Seata
全局事务，不读取交易/库存/支付库。

| 项 | 值 |
| --- | --- |
| HTTP 端口 | 8092 |
| Dubbo Provider | 20886 |
| 应用名 | `aftersale-service` |
| 数据库 | `aftersale_db`（`aftersale-service/sql/aftersale_db.sql`） |
| Kafka group | `aftersale-service`（消费 `trade-refund-status-changed`） |
| 错误码段 | 52000（5201x 售后单 / 5202x 幂等 / 5203x 审核 / 5204x 包裹 / 5205x 轨迹 / 5206x 验收 / 5207x 退款编排 / 5208x 退货入库） |
| 模块 | `aftersale-server`（实现） |

代码分层：`aftersale/domain`（售后单聚合、状态机、网关端口）→ `aftersale/application`
（申请、审核、退货、验收、退款编排、查询应用服务 + `AftersaleOperationGate` 幂等裁决）→
`aftersale/infrastructure`（PO/Mapper/仓储、Dubbo 网关实现、Kafka 消费者）→
`aftersale/controller`（HTTP 接口）→ `audit`（审核记录）→ `shipment`（退货包裹 + 物流轨迹）→
`inspection`（验收记录）→ `refund`（退款关联）→ `stock`（入库关联）→ `operation`（命令幂等）→
`outbox`（本地消息表投递）。

所有表**没有 `deleted` 列**，不配置逻辑删除（与 fulfill-service 一致）。

## 2. 领域模型与状态机

### 2.1 售后单 `aftersale_order`（+ `aftersale_item` 明细）

一笔交易订单可多张售后单（跨包裹分批寄回）。金额四段（apply/approved/refunding/refunded）
恒等于明细同名字段之和（应用在行锁下维护 + DB CHECK 守恒兜底）。

| status | 含义 | 触发 |
| --- | --- | --- |
| 10 | 申请中 | 消费者 apply（Trade 快照 + lockQuantity 占用） |
| 20 | 审核通过 | 多轮审核累计全通过（`approveRound`）；type=1 自动发起退款编排 |
| 30 | 审核拒绝 | 整单拒绝（终态，事务内 releaseQuantity 释放 Trade 占用） |
| 40 | 等待退货 | type=2 整单审核通过 |
| 50 | 退货运输中 | 包裹填物流（首次寄出） |
| 60 | 待验收 | 物流回调签收（签收 ≠ 验收） |
| 70 | 验收不通过 | 全部包裹验收完成且累计通过数量为 0 |
| 80 | 处理中 | 验收完成存在累计通过数量；退款失败回退（90→80） |
| 90 | 退款中 | 退款编排发起（startRefund：20 仅退款 / 80 退货退款） |
| 110 | 完成 | 全部退款成功（refunded ≥ approved per 明细） |
| 120 | 取消 | 消费者撤回（V1 预留） |

合法迁移：`10→20/30/120`、`20→40/90/120`、`40→50/120`、`50→60`、`60→80/70`、`70→80`、
`80→90`、`90→110/80`。

数量/金额守恒（CHECK 兜底）：`approved ≤ apply`、`refunding + refunded ≤ approved`。

### 2.2 退货包裹 `aftersale_return_shipment`（+ item / `return_logistics_track`）

一张售后单多个包裹分批寄回；`uk_tenant_carrier_tracking` 运单号防重；
`chk_return_tracking` 编码与运单号成对出现。包裹状态：10 待寄出 → 20 运输中 →
30 已签收 / 40 物流异常；10/20 → 50 已取消。跨包裹累计寄回数量 ≤ 审核通过数量
（`aftersale_item` 行锁下校验）。轨迹双幂等：`uk_track_fingerprint`（内容指纹）+
回调 eventId。

### 2.3 验收 `aftersale_inspection`（+ item）

按包裹一轮验收（`uk_inspection_round`，重新验收开新一轮）。`received = accepted + rejected`
（应用校验 + DB CHECK 双保险）。轮次状态：10 验收中 → 20 全部通过 / 30 部分通过 /
40 全部不通过。已入库明细不可重复登记（入库幂等键 aftersaleItemId 粒度仅一次成功）。

### 2.4 退款关联 `aftersale_refund_record`（+ item）

状态与 Trade 退款单一致（0 申请中 → 1 审核通过 → 2 处理中 → 3 成功 / 4 失败 / 5 关闭），
由 `trade-refund-status-changed` 事件驱动推进。`uk_trade_refund_order` 防重复关联。

### 2.5 入库关联 `aftersale_inventory_record`

`inventory_operation_no`（外部引用，`uk`）留痕 Inventory 库存操作单号；
`stock_owner_shop_id` 跟随 Inventory 库存归属（0 租户共享）。

### 2.6 命令幂等 `aftersale_operation`

`uk_tenant_operation_idempotency(tenant_id, operation_type, idempotency_key)` + request_hash
（SHA-256）。裁决：同键同参成功 → REPLAY 重放；同键同参处理中/失败 → RETRY 接管
（占位载荷恢复业务单号）；同键异参 → CONFLICT 拒绝。占位 REQUIRES_NEW 先于外部 RPC 提交，
「RPC 已生效、本地事务失败」的崩溃遗留可接管续跑。

并发防护双层：PROCEED 同键并发由唯一键兜底（抢不到占位收到处理中提示）；RETRY 接管
由认领租约 `claim_until` 互斥（默认 60s，`aftersale.operation.claim-lease-seconds`，
须大于最坏业务事务耗时）——租约未过期时重复接管收到处理中提示，防止两请求同时进入
重试分支双执行；崩溃遗留最长等待租约过期后接管。结论写入条件化：`markFailed` 仅
处理中→失败（绝不覆盖已成功结论，保证该键可 REPLAY 而非永久失败循环）；
`markSuccess` 无条件写入并清空租约（接管重试最终成功允许 失败→成功）。

## 3. 接口清单

### 3.1 HTTP（消费者端）

消费者访问令牌**不携带租户/店铺上下文**：`tenantId` 由调用方（门店端 H5/小程序所在租户）
以查询参数 `tenantId` 传入，服务端校验 `tenantId > 0`（否则 40002），并以
`(tenantId, aftersaleNo)` 定位记录——跨租户查不到即拒绝；身份 `userId` 取自访问令牌。
申请接口的 `shopId` 由请求体传入，与 `tenantId`、`userId` 一并经 Trade 快照反向校验
（不一致按 52013 越权拒绝）；退货与查询的 `shopId` 由售后单定位回填。

| 方法 | 路径 | 参数 | 说明 |
| --- | --- | --- | --- |
| POST | `/v1/aftersale/orders/{orderNo}/apply` | `tenantId`、`Idempotency-Key`、body（含 `shopId`） | 申请售后 |
| POST | `/v1/aftersale/orders/{aftersaleNo}/returns` | `tenantId`、`Idempotency-Key` | 创建退货包裹（可同时填物流） |
| POST | `/v1/aftersale/orders/{aftersaleNo}/returns/{returnNo}/dispatch` | `tenantId`、`Idempotency-Key` | 填写退货物流 |
| GET | `/v1/aftersale/orders` | `tenantId`、`status`/`type`/`page`/`size` | 我的售后单分页 |
| GET | `/v1/aftersale/orders/{aftersaleNo}` | `tenantId` | 详情（包裹/验收/退款进度聚合） |
| GET | `/v1/aftersale/orders/{aftersaleNo}/logs` | `tenantId` | 进度日志（时间升序） |

### 3.2 HTTP（店铺端，强制店铺工作空间 + 权限码）

| 方法 | 路径 | 权限码 | 说明 |
| --- | --- | --- | --- |
| POST | `/v1/aftersale/shop/orders/{aftersaleNo}/audit` | `aftersale:shop:aftersale:audit` | 审核（多轮部分通过 / 整体拒绝，Idempotency-Key） |
| POST | `/v1/aftersale/shop/returns/{returnNo}/inspect` | `aftersale:shop:returns:inspect` | 验收登记（Idempotency-Key） |
| POST | `/v1/aftersale/shop/orders/{aftersaleNo}/start-refund` | `aftersale:shop:aftersale:refund` | 发起退款编排（全额口径，Idempotency-Key） |
| GET | `/v1/aftersale/shop/orders` | `aftersale:shop:aftersale:query` | 店铺售后单分页 |
| GET | `/v1/aftersale/shop/orders/{aftersaleNo}` | `aftersale:shop:aftersale:query` | 详情聚合 |
| GET | `/v1/aftersale/shop/orders/{aftersaleNo}/logs` | `aftersale:shop:aftersale:query` | 进度日志 |

### 3.3 HTTP（物流回调，验签在 Controller）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/v1/aftersale/logistics/callback` | 退货物流轨迹回调（HMAC-SHA256 验签，密钥 `aftersale.logistics.provider.stub.callback-secret`） |

### 3.4 Dubbo Consumer（依赖）

| 契约 | 用途 | 幂等 |
| --- | --- | --- |
| `trade.api.rpc.AftersaleRpcService` | snapshot / lockQuantity / releaseQuantity / createRefund | lockQuantity 按 aftersaleNo；createRefund 按 `AFTERSALE-REFUND:{aftersaleNo}` |
| `inventory.api.rpc.InventoryOrderRpcService` | aftersaleInbound（验收入库，返回库存操作单号留痕） | `AFTERSALE-INBOUND:{aftersaleNo}:{aftersaleItemId}` |

retries=0：写操作重试交由调用方以幂等键显式重放；BusinessException 原样透传，
系统级异常转换为本域错误码。

## 4. 事件（Outbox → Kafka）

投递：每事件独立 topic（`aftersale-*`），事务提交后立即投递 + 定时扫描兜底（`locked_until`
租约崩溃接管）。

| 事件 | eventId | 触发 |
| --- | --- | --- |
| AFTERSALE_APPLIED | `AFTERSALE-APPLIED:{aftersaleNo}` | 申请建单 |
| AFTERSALE_APPROVED | `AFTERSALE-APPROVED:{aftersaleNo}` | 整单审核通过（部分通过静默） |
| AFTERSALE_REJECTED | `AFTERSALE-REJECTED:{aftersaleNo}` | 审核拒绝 |
| AFTERSALE_RETURN_SHIPPED | `AFTERSALE-RETURN-SHIPPED:{aftersaleNo}:{returnNo}` | 包裹寄出 |
| AFTERSALE_RETURN_SIGNED | `AFTERSALE-RETURN-SIGNED:{aftersaleNo}:{returnNo}` | 包裹签收 |
| AFTERSALE_INSPECTED | `AFTERSALE-INSPECTED:{aftersaleNo}:{returnNo}:{round}` | 每轮验收结论出具 |
| AFTERSALE_REFUND_CREATED | `AFTERSALE-REFUND-CREATED:{aftersaleNo}:{refundNo}` | Trade 退款单受理 |
| AFTERSALE_REFUND_SUCCEEDED | `AFTERSALE-REFUND-SUCCEEDED:{aftersaleNo}:{refundNo}` | 退款记录成功 |
| AFTERSALE_COMPLETED | `AFTERSALE-COMPLETED:{aftersaleNo}` | 售后单完成（全退完） |
| AFTERSALE_CANCELLED | `AFTERSALE-CANCELLED:{aftersaleNo}` | 售后单取消（V1 预留） |

消费：`trade-refund-status-changed`（Trade Outbox 投递，payload 含 tenantId/shopId/orderId/
refundOrderId/refundNo/refundStatus/refundAmount/fullyRefunded/occurredAtMillis）——
3 成功 → 明细 refunding→refunded，全退完主单 90→110 并发布 REFUND_SUCCEEDED / COMPLETED；
4 失败 / 5 关闭 → 明细回滚、主单 90→80（可重新发起）；0/1/2 中间态静默。
手动 ack，处理成功才提交位点；事件重放幂等（记录已达目标状态静默跳过）。

## 5. 一致性与幂等设计

- **固定加锁顺序**：主单 → 明细 → 包裹/验收/退款记录（全部行锁查询按 id 升序，防死锁）。
- **批量约定**：多记录操作 ≤ 100 条，按主键升序处理。
- **命令幂等**：全部写接口走 `aftersale_operation`（Idempotency-Key 头）；
  `AftersaleOperationGate` 独立事务占位 + 成功标记随业务事务提交 + 失败标记 REQUIRES_NEW。
- **事务内 RPC**：审核拒绝的 releaseQuantity、验收入库 aftersaleInbound、退款编排 createRefund
  均在本地事务内调用，失败整体回滚可重试（幂等键续跑不重复生效）。
- **纯本地原子**：创建/填写退货包裹无外部 RPC，RETRY 重跑安全（唯一键自愈）。
- **金额分摊**：审核金额缺省按 `apply_amount × 通过数量 ÷ 申请数量` 整除（损失留在未通过部分）。
- **Outbox 5 态**：0 待发送 / 1 发送中 / 2 已发送 / 3 待重试 / 4 死信；`next_retry_at` 指数退避、
  `locked_until` 崩溃接管。

## 6. 依赖与联调

- 交易侧：申请需订单可售后（已支付 30/40/50）、余量充足；拒绝/取消释放占用；
  退款复用 Trade SKU 维度退款链路（`skipInventoryCompensate`：type=2 置 true 避免与售后
  验收入库重复累加库存）。
- 库存侧：验收入库仓库由 Provider 定位（店铺自有启用仓按 warehouseId 升序取第一个，
  库存行不存在自动初始化 0 后累加）。
- 测试数据：`aftersale-service/sql/aftersale_test_data.sql`（9901-9907 覆盖申请中 / 审核通过 /
  拒绝 / 运输中 / 待验收 / 完成全链路，包裹 9921-9923、验收 9937、退款 9952-9953、入库 9962）。
