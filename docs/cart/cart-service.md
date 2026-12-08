# 购物车服务说明与接口文档

本文档描述 `cart-service` 的职责、鉴权机制、公共约定、接口清单与逐接口详情。所有路径、参数名、字段名、错误码均取自 `cart-service` 源码；未在代码中出现的接口不做补全。

相关文档：

- [公共模块说明](../common/README.md)
- [IAM 服务说明](../iam/iam-service.md)
- [网关说明](../gateway/README.md)
- [消费者商品接口](../product/product-consumer-api.md)

## 1. 服务概览

### 1.1 职责

购物车服务为 C 端消费者提供**按店铺 + 币种**隔离的购物车能力，覆盖：

- 按需创建或获取购物车（同 scope 幂等）
- 查询当前购物车与明细统计
- 购物车启用 / 停用状态管理
- 清空购物车（保留购物车、逻辑删除全部明细）
- 购物车明细增删改（加购、批量加购、改数量 / 勾选、单条 / 批量删除、全选 / 取消全选）
- 跨店铺 / 跨币种购物车查询（读侧，含有效 / 失效分组）
- 购物车汇总
- 结算预览（按店铺分组、过滤失效明细、计算金额）

商品**实时有效性校验**已接入：查询购物车详情与结算预览时，经 Dubbo 调用 product-service 拉取 SKU 最新快照，回写 `valid_status`、刷新价格快照。Dubbo 3.3.6 的 Provider / Consumer 均已启用，登录态通过自定义 Filter 透传 accessToken。

本期**不包含**：Trade Service 下单对接、订单商品快照固化（`cartCheckout` 仅提供只读预览）。

### 1.2 端口与文档地址

| 项目 | 值 |
| --- | --- |
| 服务端口 | `8086` |
| 应用名 | `cart-service` |
| 直连接口文档 | `http://localhost:8086/doc.html` |
| 网关聚合文档 | `http://localhost:8081/doc.html` |
| OpenAPI 原始地址 | `/v3/api-docs` |

### 1.3 模块结构

`cart-service` 是聚合 pom，包含两个子模块：

| 模块 | 打包 | 说明 |
| --- | --- | --- |
| `cart-service/cart-api` | `jar` | 对外 DTO、枚举契约，与服务端独立 |
| `cart-service/cart-server` | `jar`（Spring Boot 可执行包） | Controller、应用服务、领域模型、基础设施实现 |

`cart-server` 内部按子域（DDD 四层）划分包：

| 子域 | 职责 |
| --- | --- |
| `cart` | 聚合根 — 购物车主表（按需创建 / 查询 / 状态管理 / 清空） |
| `cartitem` | 明细子域 — 加购 / 合并 / 软删复活 / 改数量勾选 / 批量删除 / 全选 |
| `cartQuery` | 读侧 — 只读 JOIN 查询，不加载聚合；详情查询触发实时校验 |
| `cartValidation` | 商品实时校验 — 规则内核 + `CartValidationAppService` 编排 Dubbo 拉快照并回写 |
| `cartCheckout` | 结算预览 — 从购物车明细快照计算金额、按店铺分组 |

### 1.4 依赖

`cart-server` 直接依赖：

- `cart-api`
- `common-contract`：`Result`、错误码、业务异常
- `common-web`：全局异常处理、Jackson 时间格式、OpenAPI 基础配置
- `common-security`：JWT 验签、`UserContext`、默认 `SecurityFilterChain`
- `common-data`：MyBatis-Plus 分页、逻辑删除配置
- `spring-cloud-starter-alibaba-nacos-discovery`
- `spring-boot-starter-web`、`mybatis-plus-spring-boot3-starter`、`mysql-connector-j`、`redisson-spring-boot-starter`
- `product-api`：RPC 契约 `ProductCatalogRpcService` / `ProductSkuSnapshotRpcInfo`
- `org.apache.dubbo:dubbo-spring-boot-starter`、`org.apache.dubbo:dubbo-nacos-spring-boot-starter`（3.3.6，显式版本；根 pom 不 import dubbo-bom）

父模块 `cart-service` 统一 Java 21 编译级别（`<maven.compiler.release>21</maven.compiler.release>`，覆盖 Spring Boot parent 默认的 17）。

### 1.5 启动依赖

| 依赖 | 配置来源 | 说明 |
| --- | --- | --- |
| Nacos | `spring.cloud.nacos.discovery.server-addr: ${ke.addr:127.0.0.1}:8848` | 服务注册发现 |
| MySQL | `jdbc:mysql://${ke.addr}:3306/cart_db` | 库名 `cart_db`，账号 `root`，端口 3306（与 product-service 共用） |
| Redis | `${ke.addr}:6379`，`database: 0` | 会话校验、懒加载权限缓存（若后续挂 AuthorityLoader） |

`ke.addr` 默认 `127.0.0.1`；`application-dev.yaml` 将 `ke.addr` 设置为 `172.24.223.134`。默认 profile 为 `dev`。

## 2. 领域模型与约定

### 2.1 购物车唯一键

购物车按 `(tenant_id, shop_id, user_id, currency)` 四列唯一——同一消费者在同一租户的同一店铺、同一币种下有且仅有一辆购物车。该唯一键同时是应用幂等创建的依据：`POST /v1/cart` 在 scope 已存在时直接返回，不新建。

`cart_no` 遵循 `"C" + IdWorker.getId()` 格式，仅作为展示编号。

### 2.2 金额

所有金额字段单位为**分**（Long）：`price_snapshot`、`subtotal`、`selected_amount`、`group_amount`、`total_amount`。金额由 cart 域快照计算，结算预览阶段不回源商品价格（刷新价格留到 M6 后续）。

### 2.3 币种

请求 `currency` 参数遵循 ISO 4217（3 位大写，如 `TWD`、`CNY`）。缺省 `CNY`。跨币种购物车全局金额在 `/v1/cart/summary` 中故意不返回（只返回数量类统计），避免跨币种相加失真；具体金额在单店铺维度返回。

### 2.4 状态

| cart.status | 含义 |
| --- | --- |
| 1 | 正常 |
| 2 | 停用（结算预览会返回 43051 作用域无效） |

`cart_item.valid_status`：1 有效、2 SPU 下架、3 SKU 禁用、4 商品不可售、5 待校验。结算预览只累计 `valid_status=1` 且 `selected=1` 的明细；其余明细不参与结算，进入 `invalidItems` 列表。

### 2.5 userId 来源

所有购物车接口从 **JWT 令牌** 取 `userId`（`UserContext.currentUserId()`），不接受客户端传入。网关 `AuthGlobalFilter` 完成第一道 JWT 校验 + Redis 会话校验，注入 `X-User-Id`；cart-service 复用 `common-security` 的 `JwtAuthenticationFilter` 做第二道校验。

购物车是消费者自管域——消费者登录后即可访问自己购物车，不做 tenant / shop 归属校验。

### 2.6 商品实时校验（cartValidation）

`CartValidationAppService.revalidateCartItems(cartId)` 在下列入口被调起，事务内完成"拉明细 → 远程查快照 → 校验 → 回写 → bump 版本"：

| 入口 | 触发时机 | 对应需求 |
| --- | --- | --- |
| `CartQueryAppService.detail()` | 查询单店铺购物车详情时 | M5.8 |
| `CartCheckoutAppService.preview()` | 结算预览时，对每个涉及的购物车 | M7.3 / M7.4 |

处理流程：

1. 读取该 cart 下所有**未删除**明细（`findActiveByCartId`，按 `created_at, id` 升序）。
2. 取 `skuId` **去重 + 升序**，按 **100 条/片**分批调用 `ProductCatalogGateway.getSnapshots`（Dubbo）。Provider 侧硬上限 **200 条/次**，超过直接抛 `IllegalArgumentException`，防止单次 RPC 体过大打爆下游。
3. `CartValidationDomainService` 逐条按 8 条规则校验（SKU 是否存在、租户 / 店铺归属、SKU 状态、SKU-SPU 关系、SPU 状态、SPU 归属、币种、价格是否变化），输出 `CartItemValidationResult`。
4. 把结果回写到 `CartItem`（`valid_status`、`invalid_reason`、`price_snapshot`、`price_snapshot_at`），**按 itemId 升序**逐条更新。
5. `CartRepository.incrementVersion(cartId)` bump 购物车乐观锁版本；返回 0 只告警不重试（冲突概率低）。

关键约定：

- **fail-close**：Dubbo 调用异常时 `ProductCatalogGatewayRpcAdapter` 降级返回空 Map，Domain 层会把对应 SKU 判为"不存在 / 不可售"，**不会静默放行**为有效。
- **死锁防护**：`skuIds` 与 `items` 回写前均升序，Repository 内 `assertSortedAsc` 后再逐条 UPDATE，统一锁顺序。
- **软保护**：单 cart 明细数超过 500 只打 `warn` 日志后继续，不中断。
- **加购不触发校验**：新明细 `valid_status=5`（待校验），首次查询详情 / 结算预览时统一补齐。

## 3. 鉴权

### 3.1 网关路由

网关路由配置（`gateway/src/main/resources/application.yaml`）：

```yaml
- id: cart-service
  uri: lb://cart-service
  predicates:
    - Path=/api/cart/**
  filters:
    - StripPrefix=2
```

Controller 类级路径均为 `/v1/...`，不含网关前缀。对外经网关访问时：

- 网关路径：`/api/cart/v1/...`
- `StripPrefix=2` 去掉 `/api/cart` 两段后转发为 `/v1/...`

### 3.2 白名单

购物车**全部接口**都需要登录，无匿名访问场景。网关白名单与 cart-service 自身白名单均**不包含** `/api/cart/**` 或 `/v1/cart/**`。

需要先通过 IAM 登录获取 `accessToken`：

```http
POST /api/iam/v1/auth/login
Content-Type: application/json

{
  "account": "customer_only",
  "accountType": "USERNAME",
  "password": "Test@123456",
  "clientType": "PC_WEB",
  "deviceId": "dev-cart"
}
```

后续购物车接口携带：

```http
Authorization: Bearer <accessToken>
```

### 3.3 工作空间

购物车接口**不**依赖 IAM 工作空间（`/v1/workspaces/switch`）。购物车 scope 由 URL 参数 `tenantId` + `shopId` + `currency` 决定，与 `X-Tenant-Id` / `X-Shop-Id` 请求头无关。

消费者账号（IAM 已建 `customer_only`、`customer_dual`，密码 `Test@123456`）登录后即可直接访问购物车接口；若账号同时具备租户 / 店铺成员身份（`customer_dual`），仍以 URL 参数为准。

### 3.4 权限码

购物车服务 Controller **未使用** `@PreAuthorize` 权限码注解，不要求 IAM 新增 `cart:*` 权限码。`sys_permission` 表无需为购物车新增记录，`permission_test_data.sql` 无需改动。

## 4. 公共约定

### 4.1 Base URL

| 访问方式 | Base URL |
| --- | --- |
| 直连 cart-service | `http://localhost:8086` |
| 经网关 | `http://localhost:8081/api/cart` |

下文接口路径均以 Controller 中的 `/v1/...` 为准；经网关访问时在路径前加 `/api/cart`。

### 4.2 统一响应结构 `Result<T>`

所有接口返回 `common-contract` 的 `Result<T>`：

```json
{
  "code": 200,
  "msg": "success",
  "data": {}
}
```

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `code` | Integer | 业务码；成功固定 `200` |
| `msg` | String | 提示信息；成功固定 `success` |
| `data` | T | 业务数据，可能为空 |

### 4.3 时间格式

- `LocalDateTime`：`yyyy-MM-dd HH:mm:ss`（由 `common-web` 统一序列化）
- `LocalDate`：`yyyy-MM-dd`

### 4.4 错误码表

购物车服务错误码段 `43000`：cart 主域 `4301x`、cartItem 明细 `4302x`、cartValidation `4304x`、cartCheckout `4305x`。`ErrorCode.httpStatus()` 按码段推导 HTTP 状态。

#### 4.4.1 主域（CartErrorCode）

| 业务码 | 枚举 | 消息 | HTTP | 典型场景 |
| --- | --- | --- | --- | --- |
| 43011 | `CART_SCOPE_INVALID` | 购物车作用域参数不合法 | 400 | `tenantId` / `shopId` 缺失或 ≤ 0 |
| 43012 | `CART_CURRENCY_INVALID` | 购物车币种不合法 | 400 | `currency` 不是 3 位 ISO 4217 |
| 43013 | `CART_STATUS_INVALID` | 购物车状态不合法 | 400 | PATCH status 传了非 1/2 |
| 43014 | `CART_NOT_FOUND` | 购物车不存在 | 404 | 查询或操作一个 scope 下从未创建的购物车 |
| 43015 | `CART_CONCURRENT_MODIFIED` | 购物车已被修改，请重试 | 409 | 乐观锁冲突（版本号不匹配） |

#### 4.4.2 明细子域（CartItemErrorCode）

| 业务码 | 枚举 | 消息 | HTTP | 典型场景 |
| --- | --- | --- | --- | --- |
| 43021 | `CART_ITEM_NOT_FOUND` | 购物车明细不存在 | 404 | 修改 / 删除不属于当前购物车的明细 |
| 43022 | `QUANTITY_INVALID` | 商品数量必须在 1-9999 之间 | 400 | 加购或改数量越界 |
| 43023 | `BATCH_ADD_TOO_LARGE` | 批量加购单次不能超过 50 条 | 400 | 批量加购超过 50 条 |
| 43024 | `BATCH_DELETE_TOO_LARGE` | 批量删除单次不能超过 100 条 | 400 | 批量删除超过 100 条 |
| 43025 | `SKU_DUPLICATE_IN_REQUEST` | 批量加购中存在重复 SKU | 400 | 同一批次内出现相同 skuId |
| 43026 | `SELECTED_ALL_SCOPE_INVALID` | 没有可操作的购物车明细 | 404 | 空购物车调用全选 / 取消全选 |

#### 4.4.3 校验子域（CartValidationErrorCode，由 CartValidationAppService 内部使用）

| 业务码 | 枚举 | 消息 | HTTP | 典型场景 |
| --- | --- | --- | --- | --- |
| 43041 | `VALIDATION_ITEMS_EMPTY` | 待校验购物车商品不能为空 | 400 | 空列表传入 |
| 43042 | `PRODUCT_RPC_UNAVAILABLE` | 商品服务暂不可用，请稍后重试 | 503 | product-service 不可用时降级 |
| 43043 | `PRODUCT_BATCH_TOO_LARGE` | 商品批量查询数量超限 | 400 | 一次校验明细数 > 50 |

#### 4.4.4 结算子域（CartCheckoutErrorCode）

| 业务码 | 枚举 | 消息 | HTTP | 典型场景 |
| --- | --- | --- | --- | --- |
| 43051 | `CHECKOUT_SCOPE_INVALID` | 结算作用域参数不完整 | 400 | 指定了 shopId 但 tenantId 缺失；或被结算的购物车状态为停用 |
| 43052 | `CHECKOUT_NO_SELECTED_ITEMS` | 请先选择要结算的商品 | 409 | 购物车里没有任何 `selected=1` 明细 |
| 43053 | `CHECKOUT_NO_VALID_ITEMS` | 选中的商品均不可结算 | 409 | 选中的明细全部 `valid_status != 1` |

#### 4.4.5 通用错误码（`common-contract`）

| 业务码 | 枚举 | 消息 | HTTP |
| --- | --- | --- | --- |
| 40000 | `PARAM_INVALID` | 参数校验失败 | 400 |
| 40100 | `UNAUTHORIZED` | 未登录或登录已过期 | 401 |
| 40300 | `FORBIDDEN` | 无访问权限 | 403 |
| 40400 | `NOT_FOUND` | 资源不存在 | 404 |

## 5. 接口总表

共 15 个接口，来自 4 个 Controller。全部**仅需登录**（无权限码）。

### 5.1 CartController（`/v1/cart`）

| 方法 | 路径 | 说明 | 鉴权 |
| --- | --- | --- | --- |
| POST | `/v1/cart` | 按需创建或获取购物车（幂等） | 仅需登录 |
| GET | `/v1/cart` | 查询当前购物车（scope 定位） | 仅需登录 |
| PATCH | `/v1/cart/status` | 购物车状态管理（启用 / 停用） | 仅需登录 |
| DELETE | `/v1/cart/items` | 清空购物车（保留购物车主表、逻辑删除明细） | 仅需登录 |

### 5.2 CartItemController（`/v1/cartItem`）

| 方法 | 路径 | 说明 | 鉴权 |
| --- | --- | --- | --- |
| POST | `/v1/cartItem/items` | 加购 SKU（同 SKU 合并 / 软删复活） | 仅需登录 |
| POST | `/v1/cartItem/items/batch` | 批量加购（单次 ≤ 50 条） | 仅需登录 |
| PATCH | `/v1/cartItem/items/{itemId}` | 修改明细数量 / 勾选 | 仅需登录 |
| DELETE | `/v1/cartItem/items/{itemId}` | 删除单条明细 | 仅需登录 |
| DELETE | `/v1/cartItem/items?itemIds=1,2,3` | 批量删除（单次 ≤ 100 条） | 仅需登录 |
| PATCH | `/v1/cartItem/items/select-all` | 全选 | 仅需登录 |
| PATCH | `/v1/cartItem/items/unselect-all` | 取消全选 | 仅需登录 |

### 5.3 CartQueryController（`/v1`）

| 方法 | 路径 | 说明 | 鉴权 |
| --- | --- | --- | --- |
| GET | `/v1/cart/detail` | 单店铺购物车详情（含有效 / 失效分组） | 仅需登录 |
| GET | `/v1/carts` | 当前用户跨店铺购物车列表（按 scope 分组） | 仅需登录 |
| GET | `/v1/cart/summary` | 当前用户购物车汇总（不含全局金额） | 仅需登录 |

### 5.4 CartCheckoutController（`/v1/cart/checkout`）

| 方法 | 路径 | 说明 | 鉴权 |
| --- | --- | --- | --- |
| POST | `/v1/cart/checkout/preview` | 结算预览（按店铺分组、过滤失效明细） | 仅需登录 |

## 6. 接口详情

### 6.1 CartController

#### 6.1.1 POST `/v1/cart`

按需创建或获取购物车。按 `(tenantId, shopId, userId, currency)` 定位——存在则直接返回，不存在则新建，`cart_no` 由 `CartNoGenerator` 生成。

请求体 `CreateCartRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `tenantId` | Long | 是 | 租户 ID |
| `shopId` | Long | 是 | 店铺 ID |
| `currency` | String | 否 | ISO 4217 币种，缺省 `CNY` |

响应 `Result<CartInfo>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `cartId` | Long | 购物车 ID |
| `cartNo` | String | 业务编号 |
| `tenantId` | Long | 租户 ID |
| `shopId` | Long | 店铺 ID |
| `currency` | String | 币种 |
| `status` | Integer | 1 正常 / 2 停用 |
| `itemCount` | Integer | 商品种类数 |
| `totalQuantity` | Integer | 商品总数量 |
| `selectedCount` | Integer | 选中种类数 |
| `selectedQuantity` | Integer | 选中总数量 |
| `version` | Long | 乐观锁版本 |
| `createdAt` | LocalDateTime | 创建时间 |
| `updatedAt` | LocalDateTime | 更新时间 |

错误场景：
- 参数校验失败：`40000`
- 币种不合法（非 3 位 ISO 4217）：`43012`

#### 6.1.2 GET `/v1/cart`

查询当前 scope 下的购物车。若购物车不存在，返回 `43014`。

查询参数：

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `tenantId` | Long | 是 | 租户 ID |
| `shopId` | Long | 是 | 店铺 ID |
| `currency` | String | 否 | 币种，缺省 `CNY` |

响应 `Result<CartInfo>`，结构同 6.1.1。

错误场景：
- 参数缺失 `tenantId` / `shopId`：`40000`
- scope 下购物车不存在：`43014`

#### 6.1.3 PATCH `/v1/cart/status`

购物车状态变更（1 正常 / 2 停用）。停用后的购物车仍可查询，但结算预览会返回 `43051`。

请求体 `UpdateCartStatusRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `tenantId` | Long | 是 | 租户 ID |
| `shopId` | Long | 是 | 店铺 ID |
| `currency` | String | 否 | 币种，缺省 `CNY` |
| `status` | Integer | 是 | `1` 正常 / `2` 停用 |

响应 `Result<CartInfo>`，结构同 6.1.1。

错误场景：
- 参数校验失败或 `status` 非 1/2：`40000`
- 购物车不存在：`43014`
- 乐观锁冲突（并发修改）：`43015`

#### 6.1.4 DELETE `/v1/cart/items`

清空购物车。购物车主表保留（scope 复用），`cart_item` 明细全部逻辑删除（`deleted=1`）。

查询参数：

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `tenantId` | Long | 是 | 租户 ID |
| `shopId` | Long | 是 | 店铺 ID |
| `currency` | String | 否 | 币种，缺省 `CNY` |

响应 `Result<Void>`。

错误场景：
- 参数缺失：`40000`
- 购物车不存在：`43014`

---

### 6.2 CartQueryController

#### 6.2.1 GET `/v1/cart/detail`

单店铺购物车详情。读侧模型（JOIN 查询，不加载聚合）。明细按 `validStatus` 分组为 `validItems` 和 `invalidItems`。

查询前先触发 `CartValidationAppService.revalidateCartItems(cartId)`（M5.8）——经 Dubbo 拉取 SKU 最新快照，回写 `valid_status` / `price_snapshot` 后再组装视图，因此返回的是**实时校验后**的结果。

查询参数：

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `tenantId` | Long | 是 | 租户 ID |
| `shopId` | Long | 是 | 店铺 ID |
| `currency` | String | 否 | 币种，缺省 `CNY` |

响应 `Result<CartDetailInfo>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `cartId` | Long | 购物车 ID |
| `cartNo` | String | 业务编号 |
| `tenantId` | Long | 租户 ID |
| `shopId` | Long | 店铺 ID |
| `currency` | String | 币种 |
| `status` | Integer | 1 正常 / 2 停用 |
| `itemCount` | Integer | 商品种类数 |
| `totalQuantity` | Integer | 商品总数量 |
| `selectedCount` | Integer | 选中种类数（含失效） |
| `selectedQuantity` | Integer | 选中总数量（含失效） |
| `selectedAmount` | Long | 选中且有效商品金额（分） |
| `validItems` | `List<CartItemDetailInfo>` | 有效商品明细 |
| `invalidItems` | `List<CartItemDetailInfo>` | 失效商品明细 |
| `updatedAt` | LocalDateTime | 购物车更新时间 |

**CartItemDetailInfo（有效 / 失效明细同构）**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `itemId` | Long | 明细 ID |
| `spuId` | Long | SPU ID |
| `skuId` | Long | SKU ID |
| `productName` | String | 商品名称 |
| `skuName` | String | SKU 名称 |
| `specJson` | String | SKU 规格 JSON 原文 |
| `mainImage` | String | 主图 URL |
| `quantity` | Integer | 数量 |
| `selected` | Boolean | 是否选中 |
| `validStatus` | Integer | 1 有效 / 2 SPU 下架 / 3 SKU 禁用 / 4 商品不可售 / 5 待校验 |
| `invalidReason` | String | 失效原因说明 |
| `priceSnapshot` | Long | 价格快照（分） |
| `currency` | String | 币种 |
| `priceSnapshotAt` | LocalDateTime | 快照时间 |
| `subtotal` | Long | 小计 = `priceSnapshot × quantity` |
| `createdAt` | LocalDateTime | 明细创建时间 |

错误场景：
- 参数缺失：`40000`
- 购物车不存在：`43014`

#### 6.2.2 GET `/v1/carts`

当前用户跨店铺购物车列表。按 `(tenant_id, shop_id, currency)` 分组返回每辆购物车的统计信息。无请求参数（scope 由 token 中的 `userId` 决定）。

响应 `Result<List<ShopCartInfo>>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `cartId` | Long | 购物车 ID |
| `cartNo` | String | 业务编号 |
| `tenantId` | Long | 租户 ID |
| `shopId` | Long | 店铺 ID |
| `currency` | String | 币种 |
| `status` | Integer | 1 正常 / 2 停用 |
| `itemCount` | Integer | 商品种类数 |
| `totalQuantity` | Integer | 商品总数量 |
| `selectedCount` | Integer | 选中种类数 |
| `selectedQuantity` | Integer | 选中总数量 |
| `selectedAmount` | Long | 选中且有效商品金额（分） |
| `updatedAt` | LocalDateTime | 购物车更新时间 |

错误场景：仅通用 40100 未登录。

#### 6.2.3 GET `/v1/cart/summary`

当前用户购物车汇总。返回数量类统计（不含金额），避免跨币种相加失真。无请求参数。

响应 `Result<CartSummaryInfo>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `cartCount` | Integer | 非空购物车数量 |
| `itemCount` | Integer | 商品种类总数 |
| `totalQuantity` | Integer | 商品总数量 |
| `selectedCount` | Integer | 选中种类总数（含失效） |
| `selectedQuantity` | Integer | 选中总数量（含失效） |

错误场景：仅通用 40100 未登录。

---

### 6.3 CartCheckoutController

#### 6.3.1 POST `/v1/cart/checkout/preview`

结算预览。先对涉及的每个购物车触发 `revalidateCartItems` 实时校验（M7.3 商品及 SKU 重校验、M7.4 刷新价格快照），再取当前用户所有 `selected=1` 且未逻辑删除的明细，按校验后的 `valid_status` 过滤（只累计 1 有效），按 `(tenant_id, shop_id)` 分组，用刷新后的 `price_snapshot` 计算金额。

请求体 `CheckoutPreviewRequest`（可省略；省略时默认跨全部购物车预览）：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `tenantId` | Long | 否 | 指定租户；搭配 `shopId` 精确到单店铺 |
| `shopId` | Long | 否 | 指定店铺；必须与 `tenantId` 同时提供 |
| `currency` | String | 否 | 币种过滤（跨店铺预览场景可选） |

响应 `Result<CheckoutPreviewInfo>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `groups` | `List<CheckoutGroupInfo>` | 按店铺分组的可结算商品 |
| `invalidItems` | `List<CheckoutLineInfo>` | 已选中但失效的商品，不参与结算 |
| `groupCount` | Integer | 可结算分组数（`groups.size()`） |

**CheckoutGroupInfo（单个店铺分组）**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `cartId` | Long | 购物车 ID |
| `cartNo` | String | 业务编号 |
| `tenantId` | Long | 租户 ID |
| `shopId` | Long | 店铺 ID |
| `currency` | String | 币种 |
| `itemCount` | Integer | 可结算商品种类数 |
| `totalQuantity` | Integer | 可结算商品总数量 |
| `totalAmount` | Long | 可结算金额（分） |
| `lines` | `List<CheckoutLineInfo>` | 结算商品行 |

**CheckoutLineInfo（结算商品行，值拷贝解耦）**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `itemId` | Long | 明细 ID |
| `spuId` | Long | SPU ID |
| `skuId` | Long | SKU ID |
| `productName` | String | 商品名称 |
| `skuName` | String | SKU 名称 |
| `specJson` | String | SKU 规格 JSON |
| `mainImage` | String | 主图 URL |
| `quantity` | Integer | 数量 |
| `priceSnapshot` | Long | 价格快照（分） |
| `currency` | String | 币种 |
| `subtotal` | Long | 小计 = `priceSnapshot × quantity` |

错误场景：
- 参数校验失败：`40000`
- 指定了 `shopId` 但 `tenantId` 缺失：`43051`
- 被结算的购物车状态为停用：`43051`
- 购物车里没有任何选中明细：`43052`
- 选中明细全部 `valid_status != 1`：`43053`

---

### 6.4 CartItemController（`/v1/cartItem`）

明细接口全部需要登录，且都通过 URL 参数 `tenantId` + `shopId` + 可选 `currency` 定位购物车（与 `CartController` 一致，不暴露 cartId）。**公共查询参数**：

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `tenantId` | Long | 是 | 租户 ID |
| `shopId` | Long | 是 | 店铺 ID |
| `currency` | String | 否 | 币种，缺省 `CNY` |

公共前置校验（`verifyCartScope`）：scope 下购物车不存在 → `43014`；购物车已停用（status≠1）→ `43015`。所有接口成功时返回 `Result<Void>`。

> 注意区分：`CartController` 的 `DELETE /v1/cart/items` 是**清空整辆购物车**；本节的 `DELETE /v1/cartItem/items` 是**按 itemIds 删除指定明细**。

#### 6.4.1 POST `/v1/cartItem/items` 加购

请求体 `AddCartItemRequest`：

| 字段 | 类型 | 必填 | 约束 | 说明 |
| --- | --- | --- | --- | --- |
| `spuId` | Long | 是 | — | SPU ID |
| `skuId` | Long | 是 | — | SKU ID |
| `quantity` | Integer | 是 | 1–9999 | 加购数量 |

行为：购物车不存在时按需创建；同 SKU 已存在则**累加数量**；存在软删记录则**复活并合并**数量；全新 SKU 插入新明细，`selected=true`、`valid_status=5`（待校验，首次查询时补齐）。

错误场景：`40000`（参数非法）、`43014`、`43015`、`43022`（数量越界）。

#### 6.4.2 POST `/v1/cartItem/items/batch` 批量加购

请求体 `BatchAddCartItemRequest`：

| 字段 | 类型 | 必填 | 约束 | 说明 |
| --- | --- | --- | --- | --- |
| `items` | `List<AddCartItemRequest>` | 是 | 1–50 条 | 加购条目 |

行为：先校验同批次内 `skuId` 不重复，再逐条按 6.4.1 逻辑处理。整批在一个事务内完成。

错误场景：`43023`（超过 50 条）、`43025`（批次内重复 SKU）、`43022`。

#### 6.4.3 PATCH `/v1/cartItem/items/{itemId}` 修改明细

请求体 `UpdateCartItemRequest`（PATCH 风格，字段为 `null` 表示不改）：

| 字段 | 类型 | 必填 | 约束 | 说明 |
| --- | --- | --- | --- | --- |
| `quantity` | Integer | 否 | 1–9999 | 新数量 |
| `selected` | Boolean | 否 | — | 是否选中 |

路径参数 `itemId` 必须属于当前 scope 的购物车，否则 `43021`。

错误场景：`43014`、`43015`、`43021`、`43022`。

#### 6.4.4 DELETE `/v1/cartItem/items/{itemId}` 删除单条

逻辑删除单条明细（`deleted=1`）。删除后再次加购同 SKU 会软删复活并合并数量。

错误场景：`43014`、`43015`、`43021`。

#### 6.4.5 DELETE `/v1/cartItem/items?itemIds=1,2,3` 批量删除

`itemIds` 为英文逗号分隔的明细 ID，**单次最多 100 条**；任意一条不属于当前购物车 → `43021` 整体失败。批量删除前按 `itemId` **升序**逐条加锁删除，防并发死锁。

错误场景：`43014`、`43015`、`43021`、`43024`（超过 100 条）。

#### 6.4.6 PATCH `/v1/cartItem/items/select-all` / `/v1/cartItem/items/unselect-all`

对当前购物车全部有效明细批量设置 `selected=true` / `false`。购物车无任何明细 → `43026`。

错误场景：`43014`、`43015`、`43026`。

## 7. 本地调试

### 7.1 测试数据准备

cart-service 没有初始化脚本的白名单逻辑，所有测试数据通过独立 SQL 文件注入。按以下顺序执行：

```bash
# 1. IAM 基础（租户 / 店铺 / 消费者账号）
mysql -h <ke.addr> -P 3306 -u root -p iam_db < iam-service/sql/permission_test_data.sql

# 2. 商品基础（SKU / SPU / 品牌 / 分类）
mysql -h <ke.addr> -P 3307 -u root -p product_db < product-service/sql/product_test_data.sql

# 3. 购物车（复用前两步数据，引用消费者 9312/9313、SKU 9401-9423）
mysql -h <ke.addr> -P 3306 -u root -p cart_db < cart-service/sql/cart_test_data.sql
```

本仓库**不**提供 `cart_db` 建表脚本（`cart_db_final.sql` 未纳入版本控制）。首次部署需先建库建表：

```sql
CREATE DATABASE cart_db DEFAULT CHARSET utf8mb4;
USE cart_db;
-- 建表语句详见 cart-service 模块 SQL 资产（未提交仓库）
```

### 7.2 测试账号

全部消费者账号复用 IAM 已建数据：

| 账号 | sys_user.id | 身份 | 测试场景 |
| --- | --- | --- | --- |
| `customer_only` | 9312 | 纯消费者（`customer.id=9351`） | 跨租户无成员身份仍可建购物车、结算预览分组 |
| `customer_dual` | 9313 | 消费者 + alpha 租户级成员（`tenant_member.id=9409`） | 跨店铺购物车列表、跨店铺结算预览 |

统一密码：`Test@123456`（BCrypt `$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu`）。

### 7.3 典型请求示例

```http
# 1. 登录
POST /api/iam/v1/auth/login
Content-Type: application/json

{
  "account": "customer_only",
  "accountType": "USERNAME",
  "password": "Test@123456",
  "clientType": "PC_WEB",
  "deviceId": "dev-cart"
}

# 2. 获取购物车（customer_only / shop 9201）
GET /api/cart/v1/cart?tenantId=9101&shopId=9201&currency=TWD
Authorization: Bearer <accessToken>

# 3. 购物车详情（含有效 / 失效分组）
GET /api/cart/v1/cart/detail?tenantId=9101&shopId=9201&currency=TWD
Authorization: Bearer <accessToken>

# 4. 跨店铺列表
GET /api/cart/v1/carts
Authorization: Bearer <accessToken>

# 5. 结算预览（customer_dual / shop 9201 —— 9422 已失效）
POST /api/cart/v1/cart/checkout/preview
Content-Type: application/json
Authorization: Bearer <accessToken>

{
  "tenantId": 9101,
  "shopId": 9201,
  "currency": "TWD"
}
# 预期：groups[0].lines 包含 4411+4413（19800 分），invalidItems 包含 4412

# 6. 加购 SKU（customer_only / shop 9201；sku 9401 属于 spu 8601）
POST /api/cart/v1/cartItem/items?tenantId=9101&shopId=9201&currency=TWD
Content-Type: application/json
Authorization: Bearer <accessToken>

{
  "spuId": 8601,
  "skuId": 9401,
  "quantity": 2
}
# 重复加购同 skuId 会累加数量；若该明细曾被删除则会软删复活并合并数量

# 7. 修改明细（数量 / 勾选；null 字段表示不改）
PATCH /api/cart/v1/cartItem/items/{itemId}?tenantId=9101&shopId=9201&currency=TWD
Content-Type: application/json
Authorization: Bearer <accessToken>

{
  "quantity": 3,
  "selected": false
}

# 8. 取消全选
PATCH /api/cart/v1/cartItem/items/unselect-all?tenantId=9101&shopId=9201&currency=TWD
Authorization: Bearer <accessToken>
```

### 7.4 启动顺序

1. 启动 Nacos（8848）。
2. 启动 MySQL：3306 的 `iam_db`、3307 的 `product_db`、3306 的 `cart_db`（先建库建表，再执行上述 3 个测试数据脚本）。
3. 启动 Redis（6379）。
4. 启动 iam-service（8082）、product-service（8083）。product-service 会以 `dubbo` 协议在 `20881` 暴露 `ProductCatalogRpcService` Provider，并注册到 Nacos。
5. 启动 cart-service（8086），确认已注册到 Nacos；其 Dubbo Consumer 会订阅 `product-service` 的 Provider。
6. 启动 gateway（8081）。

开发期：

```bash
mvn -q clean install -DskipTests
mvn -pl cart-service/cart-server spring-boot:run
```

### 7.5 编译

Java 21，根 pom 已显式 `<maven.compiler.release>21</maven.compiler.release>`。

```bash
$env:JAVA_HOME='D:\Java\jdk-21.0.11'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
mvn -DskipTests clean compile
```

### 7.6 常见问题

| 现象 | 原因 | 解决 |
| --- | --- | --- |
| 访问 `/api/cart/**` 返回 404 | 网关未配 cart-service 路由 | 确认 `gateway/src/main/resources/application.yaml` 有 `id: cart-service` 路由，重启网关 |
| 购物车接口 401 | 未登录或 Token 过期 | 先 `POST /api/iam/v1/auth/login` 取新 accessToken |
| `GET /v1/cart?tenantId=...&shopId=...` 返回 43014 购物车不存在 | 该 scope 下从未 `POST /v1/cart` | 先 `POST` 一次，cart-service 会按需创建 |
| 结算预览返回 43053 选中商品均不可结算 | 该购物车里 `valid_status != 1` 且全部 `selected=1` | 先 `/v1/cart/detail` 看失效原因，修正后再预览 |
| 结算预览金额与预期不符 | 跨币种购物车在 summary 层返回 0；单店铺以刷新后的 `price_snapshot × quantity` 为准 | 预览前已通过 Dubbo 刷新 `price_snapshot`；若仍不符，检查 product-service 是否可达、SKU 是否有效 |
| 查询详情 / 预览时所有明细突然变成失效 | product-service 不可达，Dubbo 调用降级返回空快照，Domain 层按 fail-close 判为不可售 | 恢复 product-service 与 Nacos 注册；查看日志 `[CART][RPC] 商品目录查询失败` |
