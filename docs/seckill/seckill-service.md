# 秒杀服务（seckill-service）

## 1. 服务定位与边界

seckill-service 只承担「秒杀闸门」职责：

- 活动与配额的配置管理（MySQL）；
- 发布预热：把配额切分为多个 Redis 库存桶，并写秒杀商品快照；
- 抢购：限购额度原子预占 → 逐库存桶原子扣减 → 按实际扣减量确认限购；
- 输出请求状态与扣减成功事件（Redis Stream），订单创建由 trade 消费消息完成。

不负责：订单创建、最终库存扣减、支付、超时关单、配额回补的定时任务。

边界约束：

- 参与秒杀的 SKU 必须 `product_sku.sale_mode=2`（秒杀专供），普通下单链路遇到该值直接拒绝；
- 抢购主链路**不访问数据库**，可用库存与限购状态只在 Redis；
- `inventory-service` 仍是最终库存真源，trade 消费秒杀消息后复用普通下单链路扣减。

## 2. 技术栈与工程结构

| 关注点 | 选型 |
| --- | --- |
| Web | WebFlux + 函数式路由（`RouterFunction` / `HandlerFunction`），无注解 Controller |
| 数据访问 | Spring Data R2DBC + `io.asyncer:r2dbc-mysql`（全链路非阻塞） |
| Redis | Redisson 核心包（`org.redisson:redisson`），只使用响应式视图 |
| 鉴权 | 自建响应式 JWT `WebFilter`（common-security 为 Servlet 版，不可复用） |
| 契约 | `seckill-api`（Redis Key/状态/Stream 字段）、`common-contract`（Result、错误码、JWT 原语） |
| 端口 | 8095 |

```
seckill-server/src/main/java/com/kemall/seckill
├── activity/     活动聚合：domain（模型+仓储接口）、application、infrastructure.persistence、controller
├── skuquota/     商品配额聚合：同四层结构
├── preheat/      发布预热：domain（BucketQuotaSplitter + SeckillStorePort）、application、infrastructure.redis
├── purchase/     抢购：domain（模型 + 4 个端口 + SeckillSalePolicy）、application、infrastructure.redis、controller
├── security/     响应式 JWT 过滤、Reactor Context 主体、权限码校验（技术横切）
├── config/       Redisson、R2DBC、业务参数（技术横切）
├── error/        62000 段错误码与全局异常出口（技术横切）
└── infrastructure/ 技术共用：persistence（R2DBC 绑定）、redis（Key TTL）、web（路由工具）
```

依赖方向（严格单向）：

```
controller ──▶ application ──▶ domain ◀── infrastructure
                                  ▲            │
                                  └── port ────┘
```

- `domain` 只含业务模型、业务规则（`SeckillSalePolicy`、`BucketQuotaSplitter`）与端口接口，
  不出现 Redis Key、Lua、codec、TTL、Stream 字段、SQL 等任何技术细节；
- `application` 只依赖 `domain` 的端口与模型做流程编排，不依赖任何 `infrastructure` 具体类与配置类；
- `infrastructure` 实现端口，把 Key 命名、分片路由、脚本参数、字段映射、过期时间等技术细节收敛在适配器内；
- `controller` 只做协议转换（请求解析、登录态、权限码、统一响应）。

> 为什么不用 `redisson-spring-boot-starter`：其 `redisson-spring-data-*` 面向 Spring Data Redis 4.x，
> 与 Boot 3.5 的 spring-data-redis 3.5 不兼容。这里直接 `Redisson.create(Config)` 显式装配，
> 集群/单机由 `seckill.redis.cluster-nodes` 决定。

## 3. 数据模型

表结构见 [`seckill-service/sql/seckill_db.sql`](../../seckill-service/sql/seckill_db.sql)。

| 表 | 说明 |
| --- | --- |
| `seckill_activity` | 活动聚合：`status` 0 草稿 / 1 待开始 / 2 进行中 / 3 已结束 / 4 已取消；`published_at` 记录首次预热时间 |
| `seckill_sku` | 活动下的 SKU 配额：`quota_total`、`bucket_count`（预热回写）、`seckill_price`、`limit_per_user`、`status` |

状态机：

```
DRAFT --publish(预热成功)--> PENDING --到期(查询视图推导)--> ACTIVE --> ENDED
DRAFT/PENDING --cancel--> CANCELED
```

只有 `DRAFT` / `PENDING` 允许改配置与发布；`bucket_count` 变化会在下次预热时按新桶数重切。

## 4. Redis Key 契约

契约常量集中在 `com.kemall.seckill.api.contract.SeckillRedisKeys`，**变更必须与 trade / 消息中心同步**。
记 `A=activityId`、`S=seckillSkuId`、`i=bucketId`（0 起）。

### 4.1 库存桶（同槽，Hash Tag `{A:S:B{i}}`）

| Key | 类型 | 说明 |
| --- | --- | --- |
| `stock:{A:S:B0}` | String | 可售库存（Lua `DECRBY` / 补偿 `INCRBY`） |
| `capacity:{A:S:B0}` | String | 初始库存，核账基准 |
| `stream:{A:S:B0}` | Stream | 扣减成功事件（`XADD MAXLEN ~ stream.max-len`） |
| `deduct:{A:S:B0}` | Hash | `deductId -> requestNo\|bucketId\|quantity\|epochMilli`，成功扣减的唯一凭证 |
| `compensate:{A:S:B0}` | Hash | 补偿凭证，同格式；先写凭证再返还库存 |

`deductId = requestNo-B{i}`，同一请求在同一桶内重试复用同一 `deductId`。

### 4.2 限购（同槽，Hash Tag `{A:S:L{n}}`，`n = crc32(userId) % 256`）

| Key | 类型 | 说明 |
| --- | --- | --- |
| `limit:{A:S:L3}:used` | Hash | `userId -> 已确认购买量` |
| `limit:{A:S:L3}:rsv` | Hash | `requestId -> userId\|qty\|RESERVED\|ts`，状态 `RESERVED/CONFIRMED/RELEASED` |
| `limit:{A:S:L3}:cnt` | Hash | `userId -> 预占中总量` |

槽数固定 256，用户路由不随扩缩容变化；判定条件为 `used + cnt + qty <= limitPerUser`。

### 4.3 全局 Key

| Key | 类型 | 说明 |
| --- | --- | --- |
| `seckill:route:{A:S}` | String | 库存桶轮询游标（`INCR`），使请求在桶间轮转 |
| `seckill:req:{requestNo}` | String | 请求状态：0 处理中 / 1 抢购成功 / 2 已下单 / 3 售罄 / 4 失败（trade 只认 1） |
| `seckill:req:{requestNo}:detail` | Hash | 请求明细：activityId / seckillSkuId / skuId / quantity / bucketId / message / updatedAt |
| `seckill:sku:{S}` | Hash | 秒杀商品快照（trade 读取）：tenantId/shopId/activityId/skuId/spuId/skuName/price/originPrice/currency/startAt/endAt/status/limitPerUser/bucketCount，时间字段为 epoch 毫秒 |
| `seckill:streams` | Set | 已写入的 Stream Key 集合，供消费侧/核账扫描 |

### 4.4 编解码约定（关键）

- `seckill:req:*`、`seckill:sku:*` 使用 **Redisson 默认 codec（Kryo5）** 写入，保证 trade 侧（同样默认 codec）能读到 `"1"` 与快照字段；
- 其余 Key（库存/限购/凭证/Stream/游标）统一 **StringCodec**，Lua 脚本、`redis-cli`、核账脚本可直接读写。

## 5. Lua 脚本与原子性

脚本位于 `seckill-server/src/main/resources/lua/`，均由 `StringCodec` 的 `RScriptReactive` 执行。

| 脚本 | 作用 | 返回 |
| --- | --- | --- |
| `limit_reserve.lua` | 幂等 + 限购额度预占 | `{0,qty}` 成功 / `{1,used,pending,limit}` 超限 / `{-9}` 类型异常 |
| `stock_deduct.lua` | 单桶扣减 | `{0,qty}` 扣减成功 / `{1,qty}` 幂等已扣 / `{2,stock}` 桶不足 / `{-9}` 类型异常 |
| `limit_confirm.lua` | 按实际扣减量确认限购 | `{0,actual}` / `{-1}` 无预占 / `{-2}` 已释放 |
| `limit_release.lua` | 仅 `RESERVED` 可释放 | `{0,released}` / `{1,0}` 已确认拒绝释放 / `{2,0}` 无记录 |
| `stock_compensate.lua` | 补偿（先凭证后返还） | `{0,qty}` / `{1,0}` 已补偿 / `{-9}` 类型异常 |

`stock_deduct.lua` 的固定顺序：**扣减库存 → XADD Stream → 写扣减凭证**。

Lua 的原子性不等于事务：脚本中途运行期错误不会回滚已执行的写，因此脚本内所有写操作前先做
Key 类型与参数检查；消费侧则以「扣减凭证是否存在」判定扣减是否完整，缺失即触发主动补偿。

## 6. 抢购主流程

```
POST /v1/seckill/requests   (Idempotency-Key = requestNo, JWT 用户)
  1. 读 seckill:sku:{S} 快照 → 校验启用状态与可售窗口、限购上限
  2. SETNX seckill:req:{requestNo} = 0（并发去重）
       ├─ 已存在 → 读状态：0 返回 409；终态直接回放结果（同号不同商品返回 409）
  3. limit_reserve（限购槽位）→ 超限则置 4 并返回 62034
  4. INCR seckill:route:{A:S} 取轮询起点 → 逐桶 stock_deduct
       ├─ 返回 2（桶不足）→ 下一个桶
       ├─ 异常/超时 → 用同一 deductId 查 deduct 凭证核实：已扣即成功；未扣则同桶有限重试（bucket.max-attempts）
       └─ 重试后仍未知 → 保持 0（处理中）并返回 62044，绝不释放限购额度，交由核账收敛
  5. 扣减成功 → limit_confirm(实际扣减量) → 写 detail → seckill:req = 1
  6. 全部桶不足 → limit_release → seckill:req = 3（返回 200，status=3）
```

事件：扣减成功的 Stream 条目携带
`requestNo/deductId/bucketId/tenantId/shopId/userId/activityId/seckillSkuId/skuId/quantity`，
消息中心转 Kafka（topic `seckill-order-created`）后由 trade 消费下单。

## 7. 接口清单

### 7.1 C 端（仅需登录态）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/v1/seckill/requests` | 抢购；请求头 `Idempotency-Key` 必填；body `{seckillSkuId, quantity?}` |
| GET | `/v1/seckill/requests/{requestNo}` | 查询抢购结果（轮询/幂等回放） |

响应体 `PurchaseResult`：`requestNo / status / statusLabel / seckillSkuId / skuId / quantity / bucketId / message`。

### 7.2 管理端（登录态 + 权限码 `seckill:{tenant|shop}:{resource}:{action}`）

| 方法 | 路径 | 权限码 |
| --- | --- | --- |
| POST | `/v1/seckill/activities` | `seckill:*:activity:create` |
| GET | `/v1/seckill/activities?status=&page=&size=` | `seckill:*:activity:list` |
| GET | `/v1/seckill/activities/{activityId}` | `seckill:*:activity:detail` |
| PUT | `/v1/seckill/activities/{activityId}` | `seckill:*:activity:update` |
| POST | `/v1/seckill/activities/{activityId}/publish` | `seckill:*:activity:publish` |
| POST | `/v1/seckill/activities/{activityId}/cancel` | `seckill:*:activity:cancel` |
| GET | `/v1/seckill/activities/{activityId}/skus` | `seckill:*:sku:list` |
| POST | `/v1/seckill/activities/{activityId}/skus` | `seckill:*:sku:create` |
| PUT | `/v1/seckill/skus/{skuQuotaId}` | `seckill:*:sku:update` |
| PUT | `/v1/seckill/skus/{skuQuotaId}/status` | `seckill:*:sku:update` |

`*` 由工作空间决定：店铺空间为 `shop`，租户空间为 `tenant`；权限集合读取 `iam:perm:{version}:{cacheKey}`。

发布预热（`publish`）语义：

1. 校验活动归属与状态（仅草稿/待开始）；
2. 取启用状态的 SKU，桶数 = `min(ceil(quota_total / bucket.max-per-bucket), bucket.max-count)`，余数分摊到前面的桶；
3. 写 `seckill:sku:{S}` 快照、各桶 `stock`/`capacity`（TTL = 活动结束 + `retention-days`），登记 `seckill:streams`；
4. 回写 `seckill_sku.bucket_count`，最后把活动置为 `PENDING` 并写 `published_at`。

取消（`cancel`）：先删快照与各桶 `stock`/`capacity`（立即停止售卖），再把活动置为 `CANCELED`；
`stream`/`deduct`/`compensate` 保留至 TTL 结束，供核账。

## 8. 错误码（62000 段）

| 码 | 含义 | HTTP |
| --- | --- | --- |
| 62001 | 秒杀活动不存在 | 404 |
| 62002 | 活动当前状态不允许该操作 | 409 |
| 62003 | 活动时间不合法 | 400 |
| 62004 | 同一时间窗口内已存在同名活动 | 409 |
| 62010 | 秒杀商品配额不存在 | 404 |
| 62011 | 该 SKU 已配置在本活动中 | 409 |
| 62012 | 秒杀商品配额参数不合法 | 400 |
| 62013 | 活动未发布或没有可用的秒杀商品 | 409 |
| 62020 | 预热失败 | 500 |
| 62030 | 秒杀商品不存在或未发布 | 404 |
| 62031 / 62032 | 秒杀未开始 / 已结束 | 400 |
| 62033 | 商品已售罄 | 400 |
| 62034 | 超过每人限购数量 | 400 |
| 62040 | 抢购请求不存在 | 404 |
| 62041 | 同一请求正在处理中 | 409 |
| 62042 | 同一请求号已用于其他秒杀商品 | 409 |
| 62043 | 抢购参数不合法 | 400 |
| 62044 | 库存扣减结果未知，请稍后查询 | 409 |
| 62050 / 62051 | 库存桶 / 限购状态异常（需核账） | 500 |

## 9. 配置项

```yaml
seckill:
  redis:
    host: ${ke.addr}
    port: 6379
    database: 0
    timeout-millis: 3000
    cluster-nodes: []      # 生产填集群节点，非空即启用 Cluster
  lock-slots: 256          # 限购槽数，固定值，变更会导致用户路由漂移
  bucket:
    max-per-bucket: 1000   # 单桶上限，决定桶数
    max-count: 64          # 单商品桶数上限
    max-attempts: 3        # 结果未知时的同桶重试次数（复用同一 deductId）
  request:
    status-ttl-seconds: 86400
  stream:
    max-len: 10000
  retention-days: 7        # 活动结束后 Key 保留天数（核账窗口）
```

## 10. 核账口径（下一阶段实现）

对每个库存桶：

```
capacity - Σdeduct = stock
```

- 补偿只在扣减凭证缺失时触发，不产生 `deduct` 记录，因此**补偿不作为独立扣减项参与等式**；
- `stream` 有消息但 `deduct` 无凭证 → 触发 `stock_compensate`（先凭证后返还）；
- `deduct` 有凭证但 `stream` 无消息 → 记录异常并告警（库存已扣、事件缺失，需要人工/重放）；
- `compensate` 有凭证但库存未真正增加 → 由核账按凭证数量补差。

## 11. 本地启动

1. 执行 `seckill-service/sql/seckill_db.sql` 建库建表；
2. 启动 Nacos、MySQL、Redis；
3. `mvn -pl seckill-service/seckill-server -am spring-boot:run`（默认端口 8095，`--ke.addr=<host>` 覆盖基础设施地址）。

服务当前未接入网关路由与 Knife4j（函数式路由无注解文档），接口以本文档与 `SeckillRouterConfig` 为准。
