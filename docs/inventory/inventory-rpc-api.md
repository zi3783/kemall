# 库存内部 RPC 契约（inventory-service）

面向**内部微服务**的 Dubbo 契约，供其他服务（如下单链路的订单服务）查询库存、执行库存写操作与库存预占。**不经过网关、不对外暴露**，仅供内网服务间调用。

- 提供方：`inventory-service`（Dubbo 协议，端口 `20882`）
- 契约模块：`inventory-service/inventory-api`（`com.kemall.inventory.api.rpc`）
- 实现位置：`inventory-server` 的 `rpc.InventoryStockRpcServiceImpl` / `rpc.InventoryReservationRpcServiceImpl`
- 鉴权：复用 `common-security` 的 RPC 入口（token 透传 + Provider 侧重建上下文 + 方法级 `@PreAuthorize`），详见 [common-security · Dubbo RPC 入口安全](../common/common-security.md#17-dubbo-rpc-入口安全rpc-子包)
- 关联文档：[库存服务说明与 HTTP 接口](./inventory-service.md)

## 1. 与 HTTP 接口的区别

| 维度 | HTTP 接口 | 内部 RPC 契约 |
| --- | --- | --- |
| 协议 | Spring MVC / HTTP | Dubbo（默认 dubbo 协议） |
| 暴露范围 | 经网关 `/api/inventory/**` 对外 | 仅内网 Dubbo 端口 `20882` |
| 鉴权 | 网关 + 服务双道 JWT，`@PreAuthorize` | token 透传重建上下文，`@PreAuthorize` 同名单独生效 |
| 幂等键传递 | `Idempotency-Key` 请求头 | **方法首参数显式传递**（RPC 无 HTTP Header） |
| 异常形态 | `Result` 错误码 + HTTP 状态码 | `RpcException("code:message")`，由 `KemallRpcExceptionFilter` 统一转换 |
| 返回包装 | `Result<T>` | 直接返回 DTO（与 `ProductCatalogRpcService` 风格一致） |

**调用方必须自行生成并传入 `idempotencyKey`**（建议 = 业务单号，如订单号）。同键重复调用返回首次结果快照；同键不同请求体抛 `44041`。

## 2. InventoryStockRpcService

```java
package com.kemall.inventory.api.rpc;

public interface InventoryStockRpcService {

    List<StockDetailRpcInfo> queryBySku(long skuId);

    Map<Long, StockSummaryRpcInfo> batchQuery(StockBatchQueryRpcRequest request);

    StockDetailRpcInfo initialize(String idempotencyKey, StockInitializeRpcRequest request);

    StockDetailRpcInfo inbound(String idempotencyKey, StockInboundRpcRequest request);

    StockDetailRpcInfo adjust(String idempotencyKey, StockAdjustRpcRequest request);
}
```

| 方法 | 说明 | 权限（tenant / shop 同名） | 幂等 |
| --- | --- | --- | --- |
| `queryBySku` | 单 SKU 跨仓库存明细 | `inventory:{tenant\|shop}:stock:list` | 只读 |
| `batchQuery` | 批量 SKU 跨仓汇总，单次 ≤100 | `...:stock:list` | 只读 |
| `initialize` | 库存初始化，同键返回现有库存 | `...:stock:initialize` | 是 |
| `inbound` | 入库，实物在库原子累加 | `...:stock:inbound` | 是 |
| `adjust` | 调整（增量），可用量不足拒绝 | `...:stock:adjust` | 是 |

写操作内部均经 `StockOperationAppService` 幂等编排，并同步落操作记录与库存流水；SKU 归属经 product-service 快照校验（fail-close）。

### 2.1 主要 DTO

`StockDetailRpcInfo`：`stockId / tenantId / shopId(库存归属，0=共享) / skuId / warehouseId / onHandQty / reservedQty / safetyQty / availableQty(派生) / version / createdAt / updatedAt`。

`StockSummaryRpcInfo`：`skuId / onHandQty / reservedQty / safetyQty / availableQty / warehouseCount`。

`StockInitializeRpcRequest`：`skuId / warehouseId / onHandQty(>=0) / safetyQty(>=0，缺省 0)`。
`StockInboundRpcRequest`：`skuId / warehouseId / quantity(>0)`。
`StockAdjustRpcRequest`：`skuId / warehouseId / delta(可正可负，非 0)`。
`StockBatchQueryRpcRequest`：`skuIds`（≤100）。

## 3. InventoryReservationRpcService

```java
package com.kemall.inventory.api.rpc;

public interface InventoryReservationRpcService {

    ReservationRpcInfo reserve(String idempotencyKey, ReserveStockRpcRequest request);

    ReservationRpcInfo deduct(String idempotencyKey, String reservationNo);

    ReservationRpcInfo release(String idempotencyKey, String reservationNo);
}
```

| 方法 | 说明 | 权限 | 幂等 |
| --- | --- | --- | --- |
| `reserve` | 创建预占（all-or-nothing 拆仓分配） | `inventory:{tenant\|shop}:reservation:reserve` | 是 |
| `deduct` | 预占扣减，按原始分配明细实物与预占同减 | `...:reservation:deduct` | 是 |
| `release` | 预占释放，按原始分配明细释放预占量 | `...:reservation:release` | 是 |

约束：

- **预占须店铺发起**（调用方登录态 shopId > 0），否则抛 `44069`。
- `ReserveStockRpcRequest`：`orderNo / lines(List<ReserveOrderLineRpc>) / expireAt(缺省 +30 分钟，须晚于当前时间)`；`ReserveOrderLineRpc`：`orderLineNo / skuId / quantity(>0)`。
- 分配策略：店铺自有仓优先、其次租户共享仓；组内按绑定优先级升序；单行可拆多仓；任一行可用量不足整体失败（`44062`）。
- `deduct` / `release` 仅允许从"预占中"迁移，终态重复操作抛 `44063`；同订单重复预占抛 `44064`。
- 过期释放由 Provider 侧定时任务兜底（幂等键 `EXPIRE-{reservationNo}`），调用方无需也不能通过本契约触发 expire。

`ReservationRpcInfo`：`id / tenantId / shopId(下单店铺) / reservationNo / orderNo / status(1预占中 2已扣减 3已释放 4已过期) / expireAt / reservedAt / deductedAt / releasedAt / expiredAt / createdAt / items`；`ReservationItemRpcInfo`：`id / orderLineNo / stockId / skuId / warehouseId / shopId(实际库存归属) / quantity / createdAt`。

## 4. 错误与降级

Provider 侧 `KemallRpcExceptionFilter`（common-security，Provider Filter 链最外层 order=-10000）统一出口：

| 场景 | Consumer 收到 | 调用方建议 |
| --- | --- | --- |
| 业务异常（库存不足 44034/44062、状态非法 44063、幂等冲突 44041 等） | `RpcException("code:message")` | 解析 `:` 前错误码做业务分支 |
| `@PreAuthorize` 拒绝 | `RpcException("40300:...")` | 检查调用方登录态权限 |
| token 无效（过期 / 签名错 / 用途不符） | `RpcException`（`TokenAuthenticationFilter` 快速失败） | 不降级匿名 |
| 无 token（内部调用） | 放行，由 `@PreAuthorize` / `UserContext` 兜底 | 系统级调用应走受控通道 |
| Provider 未预期异常 | `RpcException("50000:系统繁忙，请稍后再试")` | 可重试（写操作凭幂等键安全重试） |
| Provider 不可达 / 超时 | Consumer 侧 `RpcException` | 视业务降级；**写操作降级前必须确认是否已执行**，凭幂等键重查 / 重试 |

> 参考配置：`@DubboReference(check = false, retries = 0, timeout = 3000)`。写操作不建议 Dubbo 层自动重试（retries=0），由业务层凭幂等键决定重试。

## 5. Provider 实现结构

```text
inventory-server
└── rpc
    ├── InventoryStockRpcServiceImpl         @DubboService + @PreAuthorize
    │        └─ AccessScope.current() → StockOperationAppService / StockQueryAppService → DTO 转换
    ├── InventoryReservationRpcServiceImpl   @DubboService + @PreAuthorize
    │        └─ AccessScope.current() → ReservationCommandAppService → DTO 转换
    └── （异常出口 Filter 已下沉 common-security：KemallRpcExceptionFilter）
```

与 HTTP 入口 `stock.controller` / `reservation.controller` **对称**：RPC 入口只做协议适配（取上下文 → 转 DTO → 调 AppService），不直接依赖 Mapper / PO；RPC DTO（`api.rpc.dto`）独立于 REST DTO（`api.dto`），不带校验注解。

## 6. Dubbo 配置（inventory-server）

```yaml
dubbo:
  application:
    name: inventory-service
  registry:
    address: nacos://${ke.addr:127.0.0.1}:8848
  protocol:
    name: dubbo
    port: 20882              # Provider 固定端口（product 20881，避免冲突）
    threadpool: virtual      # Dubbo 3.3.6 原生虚拟线程
  provider:
    filter: -authenticationResolver,-authenticationExceptionTranslator
  consumer:
    filter: -authenticationPrepare,-contextHolderParametersSelectedTransfer
```

> 必须排除 Dubbo 内置的 spring-security filter（Provider 反序列化 `KemallAuthentication` 不在 Jackson allowlist 会抛异常），本模块只透传 rawToken，详见 [common-security · 17.6](../common/common-security.md#176-必须禁用-dubbo-内置的-spring-security-filter)。

启动类已 `@EnableDubbo(scanBasePackages = "com.kemall.inventory")`。

## 7. 消费方接入示例

1）引入契约模块与 Dubbo starter：

```xml
<dependency>
    <groupId>com.kemall</groupId>
    <artifactId>inventory-api</artifactId>
    <version>${project.version}</version>
</dependency>
<dependency>
    <groupId>org.apache.dubbo</groupId>
    <artifactId>dubbo-spring-boot-starter</artifactId>
    <version>${dubbo.version}</version>
</dependency>
<dependency>
    <groupId>org.apache.dubbo</groupId>
    <artifactId>dubbo-nacos-spring-boot-starter</artifactId>
    <version>${dubbo.version}</version>
</dependency>
```

2）在基础设施层用 `@DubboReference` 调用，并适配为域内端口：

```java
@DubboReference(check = false, retries = 0, timeout = 3000)
private InventoryReservationRpcService inventoryReservationRpcService;

public ReservationRpcInfo reserve(String orderNo, ReserveStockRpcRequest request) {
    // idempotencyKey = 订单号；捕获 RpcException 解析 "code:message" 做业务降级
    return inventoryReservationRpcService.reserve(orderNo, request);
}
```

## 8. 本地调试与排错

1. 启动 Nacos（8848）、MySQL（`inventory_db`）、Redis（6379，Redisson 锁依赖）。
2. 启动 product-service（8083）：库存写操作的 SKU 归属校验依赖其 RPC。
3. 启动 inventory-service（8087），确认日志包含 Dubbo Provider 在 `20882` 暴露两个 RPC 接口，Nacos 可见 provider 元数据。
4. 启动消费方，携带登录态发起调用：Provider 方法体内 `UserContext` 可拿到用户信息，`@PreAuthorize` 按调用方权限码校验。

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 启动报 `The class ... KemallAuthentication ... is not in the allowlist` | 未排除 Dubbo 内置 spring-security filter | 按第 6 节配置 `dubbo.provider.filter` / `dubbo.consumer.filter` |
| Consumer 调用 `No provider available` | Provider 未注册或 20882 不通 | 检查 Nacos 注册与端口连通性 |
| 收到 `44069:...` | 调用方登录态为租户级（shopId=0）发起预占 | 预占须店铺登录态 |
| 收到 `44041:...` | 同幂等键提交了不同请求体 | 修正调用方幂等键生成逻辑（建议 = 订单号） |
| 收到 `50000:...` | Provider 未预期异常 | 查 Provider 日志 `[SEC] RPC Provider 未预期异常`，凭幂等键安全重试 |

## 9. InventoryOrderRpcService（C 端订单链路）

面向**订单服务 / 商品详情聚合服务**的 C 端契约。消费者 token 不含 tenantId/shopId，故租户上下文由调用方**显式传入**，与 B 端（第 2/3 节）根本区别如下：

| 维度 | B 端（InventoryStockRpcService / InventoryReservationRpcService） | C 端（InventoryOrderRpcService） |
| --- | --- | --- |
| 租户上下文 | `AccessScope.current()` 从 token 推导 | 调用方显式传 `tenantId`/`shopId` |
| 鉴权 | `@PreAuthorize` 权限码 | **无权限码**，改为 shop↔tenant 归属 + 状态校验 |
| 库存可见口径 | 按登录店铺归属查询 | 店铺可见 = 店铺级 + 同租户共享级 |
| 实现 | `InventoryStockRpcServiceImpl` / `InventoryReservationRpcServiceImpl` | `InventoryOrderRpcServiceImpl` |

### 9.1 接口方法

```java
public interface InventoryOrderRpcService {
    List<StockDetailRpcInfo> queryAvailable(long tenantId, long shopId, long skuId);
    Map<Long, StockSummaryRpcInfo> batchQueryAvailable(long tenantId, long shopId, List<Long> skuIds);
    ReservationRpcInfo reserve(String idempotencyKey, ReserveStockRpcRequest request);   // request 含 tenantId/shopId
    ReservationRpcInfo deduct(String idempotencyKey, long tenantId, long shopId, String reservationNo);
    ReservationRpcInfo release(String idempotencyKey, long tenantId, long shopId, String reservationNo);
}
```

- `queryAvailable` / `batchQueryAvailable`：返回**店铺可见**库存（`shop_id IN (0, shopId)`），批量 ≤100。
- `reserve`：`request.tenantId`/`request.shopId` 必填、`shopId > 0`；all-or-nothing 拆仓分配。
- `deduct` / `release`：按预占编号做状态迁移。

### 9.2 归属校验链

每个方法执行前统一经 `ShopTenancyGateway`（调 iam-service `IamTenancyRpcService`）：

1. 店铺存在；2. `shop.tenantId == 入参 tenantId`（防跨租户传参）；3. 店铺启用；4. 租户未冻结。
   任一不满足或 RPC 失败 → 抛 `44039`（fail-close）。
- 预占分配额外断言：分配到的库存 `stockShopId` 必须 ∈ {下单店铺, 0(共享)}，否则抛 `44040`。
- SKU 归属/上架状态仍由 product-service 快照校验（复用 `assertSkuUsable`）；数量充足性由 `reserveByQty` 原子条件保证。

### 9.3 分布式事务语义（TCC / Saga 选型）

预占链路为 **TCC 资源模型**，与现有接口一一对应：

| TCC 阶段 | 接口 | 语义 |
| --- | --- | --- |
| Try | `reserve` | 冻结可用量（available 减、reserved 增，实物不动） |
| Confirm | `deduct` | 实物与预占同减 |
| Cancel | `release` | 解冻预占量 |
| 超时兜底 | `expire` + 定时任务 | 防协调者失联导致永久冻结 |

**选型结论：链路层 Saga 编排（订单服务为编排者）+ 库存保持 TCC 语义接口。**

- 一期：订单服务编排 `创建订单 → reserve → 支付 → deduct / release`，用订单状态机 + 本地消息表保证可靠补偿；库存接口已幂等，编排方凭幂等键安全重试。
- **空回滚由编排方规避**：仅在 reserve 成功后才会发起 release，库存侧 `release` 对不存在单号保持报 `44061` 不改。
- 现状：trace-service 已启用 Seata 2.5.0 TCC（`OrderCreateTccAction`），Try 阶段调用库存 `reserve`，Confirm 阶段落订单并标记预占已扣减，Cancel 阶段调用库存 `release`（幂等键与下单请求一致）。
- 库存侧仍保持**幂等接口**语义（不做 `@TwoPhaseBusinessAction` 改造）：编排方凭幂等键安全重试，空回滚由编排方规避——仅在 reserve 成功后才会发起 release，库存侧 `release` 对不存在单号保持报 `44061`。
- AT 模式不采用（与现有原子条件 UPDATE + 幂等设计重复，全局锁损害高并发）。
