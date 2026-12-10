# 库存服务说明与接口文档

本文档描述 `inventory-service` 的职责、领域模型、并发与幂等设计、HTTP 接口清单、定时任务与错误码。所有路径、参数名、字段名、错误码均取自 `inventory-service` 源码；未在代码中出现的接口不做补全。

相关文档：

- [公共模块说明](../common/README.md)
- [common-security · Dubbo RPC 入口安全](../common/common-security.md#17-dubbo-rpc-入口安全rpc-子包)
- [库存内部 RPC 契约](./inventory-rpc-api.md)
- [商品内部 RPC 契约](../product/product-rpc-api.md)（库存经 Dubbo 调用商品 SKU 快照做归属校验）

## 1. 服务概览

### 1.1 职责

库存服务为多租户电商提供**仓库、库存数量、库存操作幂等、库存流水、库存预占**五个子域能力：

- 仓库管理：租户 / 店铺仓库的创建、编辑、启停、查询
- 店铺仓库绑定：绑定 / 解绑、默认仓（同店铺唯一）、优先级、可用仓查询
- 库存数量：初始化、入库、调整（增量），单仓明细与跨仓汇总查询
- 库存操作：所有写操作的幂等编排（同幂等键跨实例串行化、结果快照重放）
- 库存流水：append-only 审计流水，记录实物 / 预占双边变化量与前后值
- 库存预占：下单预占（all-or-nothing 拆仓分配）、扣减、释放、过期释放

商品归属实时校验已接入：库存写操作经 Dubbo 调用 product-service 的 `ProductCatalogRpcService` 拉取 SKU 快照，校验 SKU 归属与可用性（fail-close：RPC 失败按不可用处理）。

本期**不包含**：与 Trade Service 的下单对接（由订单服务作为 Consumer 调用本服务的 Dubbo 契约，见 [inventory-rpc-api.md](./inventory-rpc-api.md)）。

### 1.2 端口与文档地址

| 项目 | 值 |
| --- | --- |
| 服务端口 | `8087` |
| Dubbo Provider 端口 | `20882` |
| 应用名 | `inventory-service` |
| 直连接口文档 | `http://localhost:8087/doc.html` |
| 网关聚合文档 | `http://localhost:8081/doc.html` |
| OpenAPI 原始地址 | `/v3/api-docs` |

### 1.3 模块结构

`inventory-service` 是聚合 pom，包含两个子模块：

| 模块 | 打包 | 说明 |
| --- | --- | --- |
| `inventory-service/inventory-api` | `jar` | 对外 DTO（`api.dto`）与 Dubbo 契约（`api.rpc`），与服务端独立 |
| `inventory-service/inventory-server` | `jar`（Spring Boot 可执行包） | Controller、RPC Provider、应用服务、领域模型、基础设施实现、定时任务 |

`inventory-server` 内部按子域（DDD 四层）划分包：

| 子域 | 包 | 职责 |
| --- | --- | --- |
| 仓库 | `warehouse` | `Warehouse` 聚合根、`ShopWarehouseBinding`、默认仓唯一、双 Repository |
| 库存 | `stock` | `InventoryStock` 聚合根、`StockQty` 值对象、`ProductCatalogGateway` 端口 + RPC Adapter |
| 操作 | `stock.operation` | `StockOperation` 实体、`OperationType`、幂等编排器 `StockOperationAppService` |
| 流水 | `stock.log` | `StockLog` 实体（append-only）、6 维查询 |
| 预占 | `reservation` | `StockReservation` 状态机、`StockReservationItem` 分配快照、`AllocationStrategy` 拆仓分配、过期释放 Job |
| RPC 入口 | `rpc` | `InventoryStockRpcServiceImpl` / `InventoryReservationRpcServiceImpl`（`@DubboService`） |

### 1.4 依赖

`inventory-server` 直接依赖：

- `inventory-api`
- `common-contract`：`Result`、分页、错误码、业务异常
- `common-web`：全局异常处理、Jackson 时间格式、OpenAPI 基础配置
- `common-security`：JWT 验签、`UserContext`、方法级 `@PreAuthorize`、Dubbo token 透传与 RPC 异常出口 Filter
- `common-data`：MyBatis-Plus 字段自动填充（`created_at` / `updated_at`）
- `spring-cloud-starter-alibaba-nacos-discovery`
- `spring-boot-starter-web`、`mybatis-plus-spring-boot3-starter`、`mysql-connector-j`
- `redisson-spring-boot-starter`：分布式锁（默认仓唯一 / 幂等串行化 / 定时任务互斥）
- `product-api`：RPC 契约 `ProductCatalogRpcService`
- `org.apache.dubbo:dubbo-spring-boot-starter`、`dubbo-nacos-spring-boot-starter`（3.3.6，显式版本）

父模块 `inventory-service` 统一 Java 21 编译级别。

### 1.5 启动依赖

| 依赖 | 配置来源 | 说明 |
| --- | --- | --- |
| Nacos | `spring.cloud.nacos.discovery.server-addr: ${ke.addr:127.0.0.1}:8848` | 服务注册发现；Dubbo 注册中心复用同一地址 |
| MySQL | `jdbc:mysql://${ke.addr}:3306/inventory_db` | 库名 `inventory_db`，7 张表，**无 deleted 列**（不启用逻辑删除） |
| Redis | `${ke.addr}:6379`，`database: 0` | Redisson 分布式锁、懒加载权限缓存 |

`ke.addr` 默认 `127.0.0.1`；`application-dev.yaml` 将其设置为开发环境地址。默认 profile 为 `dev`。

## 2. 领域模型与约定

### 2.1 操作店铺与库存归属分离（核心约定）

库存模型中两个店铺维度必须区分：

| 维度 | 含义 | 取值 |
| --- | --- | --- |
| `operatingShopId`（操作店铺） | 登录上下文中的店铺，即"谁在操作" | 租户级用户为 `0`，店铺用户为店铺 ID |
| `stockShopId`（库存归属） | 库存行实际归属的店铺 | `0` = 租户共享库存，`>0` = 店铺私有库存 |

落库映射：`stock_log.shop_id` = 操作店铺，`stock_log.stock_shop_id` = 库存归属；`stock_reservation_item.shop_id` = 实际库存归属。

授权规则：仓库 / 库存的归属校验按 `owner == operatingShopId` 执行——租户用户（shopId=0）操作共享仓 / 共享库存，店铺用户操作自有仓 / 自有库存。

**预占例外**：预占必须由店铺发起（`shop_id > 0`），租户级用户无预占操作权限，违反时抛 `44069`。但预占分配时可拆到租户共享仓（明细的 `stock_shop_id` 可为 0）。

### 2.2 库存数量（StockQty）

`inventory_stock` 一行 = `(tenant_id, stock_shop_id, sku_id, warehouse_id)` 唯一：

- `on_hand_qty`：实物在库；`reserved_qty`：预占；`safety_qty`：安全库存
- **可用库存为派生值，不落库**：`available = max(on_hand - reserved - safety, 0)`
- `version`：乐观锁版本，每次原子 UPDATE 自增

### 2.3 预占状态机（ReservationStatus）

| status | 含义 | 可迁移到 |
| --- | --- | --- |
| 1 | 预占中 | 2 已扣减 / 3 已释放 / 4 已过期 |
| 2 | 已扣减 | 终态 |
| 3 | 已释放 | 终态 |
| 4 | 已过期 | 终态 |

状态迁移在 `FOR UPDATE` 行锁内完成，终态不可重复迁移（重复操作抛 `44063`）。扣减 / 释放 / 过期均按 `stock_reservation_item` 的**原始分配快照**逐行执行，不重新分配。

### 2.4 预占分配策略（AllocationStrategy）

下单预占为 **all-or-nothing**：任一订单行可用量不足则整体失败（`44062`），不产生部分预占。

分配顺序：**店铺自有仓优先，其次租户共享仓**；组内按绑定优先级 `priority`、`bindingId` 升序；单行可拆多仓（一订单行 × 一仓库 × 一 SKU 一条分配明细）。`expire_at` 缺省为当前时间 + 30 分钟，必须晚于当前时间。

### 2.5 库存操作幂等（stock_operation）

所有库存写操作（初始化 / 入库 / 调整 / 预占 / 扣减 / 释放 / 过期）经 `StockOperationAppService.execute` 统一编排：

1. 以 `(tenant_id, shop_id, idempotency_key)` 获取 Redisson 串行化锁；
2. 同键已有成功操作 → 直接重放结果快照（`result_json`），不重复执行；
3. 同键但请求体 SHA-256 哈希不同 → 抛 `44041` 幂等键冲突；
4. 首次执行 → 业务变更 + 流水 + 操作记录同事务落库；
5. `operation_no` 格式 `INV-{TYPE}-{snowflake}`。

调用方必须传入唯一 `idempotencyKey`（HTTP 经 `Idempotency-Key` 请求头，RPC 经方法首参数），建议 = 业务单号（如订单号）。

### 2.6 库存流水（stock_log，append-only）

流水只插不改，记录实物 / 预占**双边**变化量与前后值，不变量由 DB CHECK 兜底：

```
after_on_hand  = before_on_hand  + change_on_hand
after_reserved = before_reserved + change_reserved
```

一次预占拆仓会产生多条归属不同的流水；一条操作通过 `operation_id` / `operation_no` 关联其全部流水。批量写入单次上限 100 条（`44052`）。

## 3. 并发控制设计

| 机制 | 位置 | 说明 |
| --- | --- | --- |
| Redisson 锁 `inv:binding:default:{tenant}:{shop}` | 默认仓设置 / 绑定 / 解绑 | wait 3s、lease 30s；保证同店铺最多一个启用默认仓 |
| Redisson 锁 `inv:op:idem:{tenant}:{shop}:{key}` | 全部写操作幂等编排 | wait 5s、lease 60s（覆盖 SKU 归属 RPC 校验）；同键跨实例串行 |
| Redisson 锁 `inv:job:expire-reservation` | 过期预占释放定时任务 | wait 0（拿不到即跳过）、lease 120s；多实例互斥 |
| 原子条件 UPDATE | `inventory_stock` | `inboundByQty`（累加 + version+1）、`adjustByQty`（条件 `on_hand+delta>=reserved+safety`）、`reserveByQty`（条件 `on_hand-reserved-safety>=qty`）、`deductByQty` / `releaseByQty`（条件 `reserved>=qty`）；影响行数 = 0 即失败 |
| `insertIgnore` | 库存初始化 | `ON DUPLICATE KEY` 兜底，先补行再累加 |
| 唯一键 | 各表 | 绑定冲突 `44026`、订单重复预占 `44064` 等由 DB 唯一键最终兜底 |
| `FOR UPDATE` 行锁 | 预占状态迁移、库存行读取 | 串行化状态迁移，防并发双重扣减 / 释放 |

约束：全程禁止 JVM `synchronized` 保护共享资源（多实例无效且与虚拟线程不兼容）；Redisson 锁均在 `finally` 中判 `isHeldByCurrentThread()` 后释放。

## 4. HTTP 接口清单

统一约定：需登录；租户 / 店铺上下文由 JWT 解析，不接受客户端传入；写操作（除绑定类）需 `Idempotency-Key` 请求头；分页参数 `page`（默认 1）、`size`（默认 20，上限 100）。

### 4.1 仓库 `/v1/warehouses`

| 方法 | 路径 | 说明 | 权限（tenant / shop 同名单独授权） |
| --- | --- | --- | --- |
| POST | `/v1/warehouses` | 创建仓库 | `inventory:{tenant\|shop}:warehouse:create` |
| PATCH | `/v1/warehouses/{warehouseId}` | 编辑仓库 | `...:warehouse:update` |
| PATCH | `/v1/warehouses/{warehouseId}/status` | 启用 / 停用 | `...:warehouse:status` |
| GET | `/v1/warehouses/{warehouseId}` | 仓库详情 | `...:warehouse:read` |
| GET | `/v1/warehouses` | 仓库分页列表 | `...:warehouse:list` |

### 4.2 店铺仓库绑定 `/v1/shop-warehouses`（仅店铺用户）

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| POST | `/v1/shop-warehouses/bindings` | 绑定仓库（已软停用绑定复活） | `inventory:shop:binding:bind` |
| DELETE | `/v1/shop-warehouses/bindings/{bindingId}` | 解绑（停用并取消默认） | `inventory:shop:binding:unbind` |
| PATCH | `/v1/shop-warehouses/bindings/{bindingId}/default` | 设置默认仓 | `inventory:shop:binding:default` |
| PATCH | `/v1/shop-warehouses/bindings/{bindingId}/priority` | 调整优先级 | `inventory:shop:binding:priority` |
| GET | `/v1/shop-warehouses/available` | 可用仓库（绑定启用 + 仓库启用，按优先级升序） | `inventory:shop:binding:list` |
| GET | `/v1/shop-warehouses/default` | 默认仓库（未设置返回 null） | `inventory:shop:binding:list` |

### 4.3 库存 `/v1/stocks`

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| POST | `/v1/stocks/initialize` | 库存初始化（幂等，同键返回现有库存） | `inventory:{tenant\|shop}:stock:initialize` |
| POST | `/v1/stocks/inbound` | 入库（实物在库原子累加） | `...:stock:inbound` |
| POST | `/v1/stocks/adjust` | 调整（增量，可用量不足拒绝） | `...:stock:adjust` |
| GET | `/v1/stocks?skuId=` | 单 SKU 跨仓库存明细 | `...:stock:list` |
| POST | `/v1/stocks/batch-query` | 批量 SKU 汇总（≤100） | `...:stock:list` |
| GET | `/v1/stocks/by-warehouse/{warehouseId}` | 按仓库分页查询 | `...:stock:list` |
| GET | `/v1/stocks/shop` | 按店铺分页查询 | `...:stock:list` |

### 4.4 库存流水 `/v1/stock-logs`（均要求 `...:stock:list`）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/v1/stock-logs/by-sku` | 按 SKU 分页查询 |
| GET | `/v1/stock-logs/by-warehouse/{warehouseId}` | 按仓库分页查询 |
| GET | `/v1/stock-logs/by-biz` | 按业务单号查询 |
| GET | `/v1/stock-logs/by-operation-no/{operationNo}` | 按操作编号查询 |
| GET | `/v1/stock-logs/by-type` | 按操作类型分页查询 |
| GET | `/v1/stock-logs/by-result` | 按操作结果分页查询 |

### 4.5 库存预占 `/v1/reservations`

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| POST | `/v1/reservations/reserve` | 创建预占（all-or-nothing） | `inventory:{tenant\|shop}:reservation:reserve` |
| POST | `/v1/reservations/{reservationNo}/deduct` | 预占扣减（实物与预占同减） | `...:reservation:deduct` |
| POST | `/v1/reservations/{reservationNo}/release` | 预占释放 | `...:reservation:release` |
| POST | `/v1/reservations/{reservationNo}/expire` | 预占过期释放（手工） | `...:reservation:expire` |
| GET | `/v1/reservations/by-order/{orderNo}` | 按订单号查询（含明细） | `...:reservation:list` |
| GET | `/v1/reservations/{reservationNo}` | 按预占编号查询（含明细） | `...:reservation:list` |
| GET | `/v1/reservations/{reservationNo}/items` | 查询分配明细 | `...:reservation:list` |
| GET | `/v1/reservations/expired-stats` | 过期预占积压数量（监控，全租户） | 仅 `inventory:tenant:reservation:list` |

## 5. 定时任务：过期预占释放

`ExpiredReservationReleaseJob`（`reservation.application.job`）：

- **调度**：Spring `@Scheduled(cron = "0 */1 * * * ?")` 每分钟执行；启动类已 `@EnableScheduling`。核心逻辑独立为 `doReleaseExpired()`，后期可平移 xxl-job（仅替换调度入口）。
- **多实例互斥**：Redisson 锁 `inv:job:expire-reservation`，wait 0（他实例在执行则跳过本轮）、lease 120s。
- **分批扫描**：`status=1 AND expire_at < NOW(3) AND id > lastId ORDER BY id LIMIT 100`，游标分页（利用 `idx_expire_status(status, expire_at, id)` 索引），单批上限 100。
- **逐条释放**：调 `ReservationCommandAppService.expire`，`tenantId/shopId` 取自预占记录（不依赖登录上下文），幂等键固定为 `EXPIRE-{reservationNo}`，重复执行安全。
- **失败重试**：单条失败记 warn 日志继续下一条；不引入额外重试框架，下一轮调度自然重试（expire 幂等 + 状态机兜底）。
- **监控**：`GET /v1/reservations/expired-stats` 返回当前过期未释放积压数量；任务日志输出 `total/success/failed/duration`。

## 6. 错误码（库存服务 44000 段）

### 6.1 warehouse 4401x

| 码 | 含义 | HTTP |
| --- | --- | --- |
| 44011 | 仓库类型不合法 | 400 |
| 44012 | 仓库状态不合法 | 400 |
| 44013 | 仓库不存在 | 404 |
| 44014 | 仓库编码已存在 | 409 |
| 44015 | 仓库地址不是合法 JSON | 400 |

### 6.2 binding 4402x

| 码 | 含义 | HTTP |
| --- | --- | --- |
| 44021 | 店铺仓库绑定不存在 | 404 |
| 44022 | 绑定时店铺不能为空 | 400 |
| 44023 | 无权绑定该仓库 | 403 |
| 44024 | 仓库已停用，无法绑定 | 400 |
| 44025 | 优先级不合法 | 400 |
| 44026 | 绑定关系并发冲突，请重试 | 409 |
| 44027 | 设置默认仓库繁忙，请重试（分布式锁超时） | 409 |
| 44028 | 绑定状态不合法 | 400 |

### 6.3 stock 4403x

| 码 | 含义 | HTTP |
| --- | --- | --- |
| 44031 | 库存数量不合法 | 400 |
| 44032 | 库存不存在 | 404 |
| 44033 | 库存已初始化 | 409 |
| 44034 | 可用库存不足 | 409 |
| 44035 | 库存已被修改，请重试 | 409 |
| 44036 | 仓库归属与库存归属不一致 | 400 |
| 44037 | SKU 不存在或无权操作 | 400 |
| 44038 | SKU 批量数量超过上限 | 400 |
| 44039 | 店铺不存在、已停用或与租户归属不匹配（C 端归属校验） | 403 |
| 44040 | 库存归属与下单店铺不匹配 | 403 |

### 6.4 operation 4404x

| 码 | 含义 | HTTP |
| --- | --- | --- |
| 44041 | 幂等键已被不同请求使用 | 409 |
| 44042 | 操作记录不存在 | 404 |
| 44043 | 请求哈希不合法 | 400 |
| 44044 | 操作类型不合法 | 400 |
| 44045 | 操作繁忙，请重试（幂等锁超时） | 409 |

### 6.5 log 4405x

| 码 | 含义 | HTTP |
| --- | --- | --- |
| 44051 | 流水不存在 | 404 |
| 44052 | 流水批量数量超过上限 | 400 |
| 44053 | 流水查询条件不合法 | 400 |

### 6.6 reservation 4406x

| 码 | 含义 | HTTP |
| --- | --- | --- |
| 44061 | 预占单不存在 | 404 |
| 44062 | 可用库存不足，预占失败 | 409 |
| 44063 | 预占状态不允许该操作 | 409 |
| 44064 | 该订单已存在预占 | 409 |
| 44065 | 预占并发冲突，请重试 | 409 |
| 44066 | 订单行数量或预占明细数量超过上限 | 400 |
| 44067 | 预占数量不合法 | 400 |
| 44068 | 过期时间不合法 | 400 |
| 44069 | 预占操作必须由店铺发起 | 400 |

## 7. 本地调试与排错

1. 启动 Nacos（8848）、MySQL（`inventory_db`，执行建表脚本）、Redis（6379）。
2. 启动 product-service（8083，Dubbo 20881）：库存写操作的 SKU 归属校验依赖其 `ProductCatalogRpcService`。
3. 启动 inventory-service（8087，Dubbo 20882），确认注册到 Nacos，且 Dubbo Provider 暴露 `InventoryStockRpcService` / `InventoryReservationRpcService`。
4. 文档：`http://localhost:8087/doc.html`；业务接口经网关 `/api/inventory/v1/...`。

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 写操作返回 44037 | SKU 归属校验失败或 product-service 不可达（fail-close） | 确认 SKU 归属与上下文一致；检查 product-service 与 Dubbo 20881 连通性 |
| 返回 44045 / 44027 | Redisson 锁等待超时（同键并发过高） | 按幂等语义重试；排查是否有同键长时间未释放 |
| 启动报 Redisson 连接失败 | Redis 未启动或 `ke.addr` 错误 | 检查 `spring.data.redis.*` 与 Redis 6379 |
| 定时任务不释放过期预占 | 他实例持锁 / 锁租期未到期 | 属正常互斥；查 `expired-stats` 积压与任务日志 |
| 预占返回 44069 | 租户级用户（shopId=0）发起预占 | 预占须店铺登录态发起 |
