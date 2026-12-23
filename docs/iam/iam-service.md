# IAM 服务说明与接口文档

本文档描述 `iam-service` 的职责、认证鉴权机制、公共约定、接口清单与逐接口详情。所有路径、参数名、字段名、权限码均取自 `iam-service` 源码；未在代码中出现的接口不做补全。

相关文档：

- [公共模块说明](../common/README.md)
- [网关说明](../gateway/README.md)

## 1. 服务概览

### 1.1 职责

IAM（Identity and Access Management）服务负责统一身份与权限管理，覆盖：

- 账号注册、登录、刷新、登出、改密、会话管理
- 用户资料、手机号/邮箱绑定与解绑、验证码发送
- 消费者（customer）身份注册与资料
- 消费者租户/店铺空间切换、当前空间查询、离开空间（独立上下文协议，仅写 Redis，不重签 Token）
- 租户、店铺、租户成员、平台成员管理
- 工作空间列表、当前工作空间、工作空间切换（重新签发 Token）
- 角色、角色权限关联、成员角色分配、权限字典与当前权限

### 1.2 端口与文档地址

| 项目 | 值 |
| --- | --- |
| 服务端口 | `8082` |
| Dubbo Provider 端口 | `20883` |
| 应用名 | `iam-service` |
| 直连接口文档 | `http://localhost:8082/doc.html` |
| 网关聚合文档 | `http://localhost:8081/doc.html` |
| OpenAPI 原始地址 | `/v3/api-docs` |

### 1.3 模块结构

| 模块 | 打包 | 说明 |
| --- | --- | --- |
| `iam-service` | `pom` | 父模块，统一 Java 17 编译级别、Spring Web、MyBatis-Plus、MySQL 驱动、Spring Security、Redisson、JJWT 依赖 |
| `iam-api` | `jar` | 对外 DTO、枚举契约，供 `iam-server` 依赖 |
| `iam-server` | `jar`（Spring Boot 可执行包） | 全部 Controller、RPC Provider、应用服务、领域模型、基础设施实现 |

### 1.4 内部 RPC 契约（Dubbo）

`iam-api` 的 `rpc` 包暴露内网 Dubbo 契约，Provider 位于 `iam-server` 的 `rpc` 包（启动类已 `@EnableDubbo`，端口 `20883`）。复用 common-security 的 RPC 入口安全（token 透传 + 上下文重建），Dubbo 配置已排除内置 spring-security filter。

| 接口 | 方法 | 说明 |
| --- | --- | --- |
| `IamTenancyRpcService` | `ShopTenancyRpcInfo getShopTenancy(long shopId)` | 查询店铺-租户归属与双方状态（`shopId/tenantId/shopStatus/tenantStatus`）；店铺不存在返回 null。供内部服务（如库存服务 C 端入口）校验调用方传入的 shopId↔tenantId 归属关系。**不加方法级权限**：调用方透传的可能是消费者 token（无权限码），安全性由内网端口与只读语义保证 |

### 1.4 依赖

`iam-server` 直接依赖：

- `iam-api`
- `common-web`：统一 `Result` 响应、全局异常处理、Jackson 时间格式、OpenAPI 基础配置
- `common-security`：JWT 验签、第二重 JWT 过滤器、默认 `SecurityFilterChain`、方法级安全、`AuthorityLoader` 契约
- `common-data`：数据访问公共能力
- `spring-cloud-starter-alibaba-nacos-discovery`

父模块 `iam-service` 提供：Spring Web、MyBatis-Plus、MySQL Connector、Spring Security、Redisson、JJWT。

### 1.5 启动依赖

| 依赖 | 配置来源 | 说明 |
| --- | --- | --- |
| Nacos | `spring.cloud.nacos.discovery.server-addr: ${ke.addr:127.0.0.1}:8848` | 服务注册发现 |
| MySQL | `jdbc:mysql://${ke.addr}:3306/iam_db` | 库名 `iam_db`，账号 `root` |
| Redis | `${ke.addr}:6379`，`database: 0` | 会话、验证码、权限缓存 |

`ke.addr` 默认 `127.0.0.1`；`application-dev.yaml` 将 `ke.addr` 设置为 `172.24.223.134`。默认 profile 为 `dev`。

## 2. 认证与鉴权

### 2.1 登录流程时序

登录接口 `POST /v1/auth/login` 在 IAM 白名单中，网关白名单对应 `/api/iam/v1/auth/login`。

```mermaid
sequenceDiagram
    participant C as 客户端
    participant G as 网关(8081)
    participant I as IAM(8082)
    participant AM as AuthenticationManager
    participant P as AccountAuthenticationProvider
    participant DB as MySQL
    participant R as Redis

    C->>G: POST /api/iam/v1/auth/login
    G->>I: POST /v1/auth/login（StripPrefix=2，白名单放行）
    I->>AM: authenticate(AccountAuthenticationToken)
    AM->>P: authenticate
    P->>DB: 按 accountType 查用户、校验密码、校验 canLogin()
    P-->>AM: principal = User
    AM-->>I: Authentication
    I->>R: 创建 Session（iam:session:{sessionId}）
    I->>R: 保存 Refresh Token 哈希
    I->>DB: 更新最后登录时间
    I->>DB: 解析身份（消费者/租户成员/平台成员）
    I-->>C: Result<LoginResponse>{userInfo, tokenInfo}
```

登录成功后返回 `accessToken` 与 `refreshToken`，`tokenType` 固定为 `Bearer`。

### 2.2 Token 使用方式

- 受保护接口需携带请求头：`Authorization: Bearer <accessToken>`。
- JWT 签名算法为 HS256，`issuer=iam`，`audience=kemall-api`。
- Access Token 有效期 `kemall.security.jwt.access-expiration: 1800` 秒。
- Refresh Token 有效期 `kemall.security.jwt.refresh-expiration: 604800` 秒。
- JWT Claims 包含：`sub`（用户 ID）、`sessionId`、`tenantId`、`shopId`、`memberId`、`platformMemberId`、`tokenPurpose`（`ACCESS` / `REFRESH`）、`jti`、`iat`、`exp`。
- 刷新接口 `POST /v1/auth/refresh` 采用轮换机制：校验旧 Refresh Token → 比对会话中保存的 Refresh 哈希 → 签发新 Token → 覆盖哈希并延长会话。旧 Refresh Token 再次使用会撤销整个会话（`40205`）。
- 会话存储 Redis Key：
  - `iam:session:{sessionId}`：会话主体，TTL 与 Refresh 有效期一致
  - `iam:user:sessions:{userId}`：用户会话索引集合
- 消费者空间上下文 Redis Key（独立于工作空间协议，见 5.5.5）：
  - `iam:consumer:space:{sessionId}`：消费者空间上下文 JSON，TTL 与 Refresh 有效期一致；读取方必须先校验会话有效（fail-close），会话过期/撤销后上下文不可用

### 2.3 网关前缀与 StripPrefix

网关路由配置（`gateway/src/main/resources/application.yaml`）：

```yaml
- id: iam-service
  uri: lb://iam-service
  predicates:
    - Path=/api/iam/**
  filters:
    - StripPrefix=2
```

Controller 类级路径均为 `/v1/...`，不含网关前缀。对外经网关访问时：

- 网关路径：`/api/iam/v1/...`
- `StripPrefix=2` 去掉 `/api/iam` 两段后转发为 `/v1/...`

网关白名单路径为 `/api/iam/v1/auth/login`、`/api/iam/v1/auth/refresh`、`/api/iam/v1/user/register`、`/api/iam/v1/user/password/reset`、`/api/iam/v1/user/verification-code`、`/api/iam/v1/customer/register`。

### 2.4 鉴权机制

1. 网关 `AuthGlobalFilter` 完成第一道 JWT 校验，并校验 Redis 会话有效性；通过后注入 `X-User-Id`、`X-Session-Id`、`X-Tenant-Id`、`X-Shop-Id`、`X-Member-Id`、`X-Platform-Member-Id` 等内部请求头。
2. IAM 复用 `common-security` 的 `JwtAuthenticationFilter` 做第二道校验：验签 Access Token，并与 `X-User-Id` 交叉校验；不一致或验签失败返回 HTTP 401 + `Result`（`40100`）。
3. 权限集合采用懒加载：`LazyAuthoritySet` 在 `@PreAuthorize` 首次评估时调用 `AuthorityLoader`。
4. Controller 使用 `@PreAuthorize("hasAuthority('权限码')")` 做权限码校验；鉴权失败由全局异常处理返回 HTTP 403 + `40300`。
5. 未列出的业务接口默认仅要求登录，无权限码。

### 2.5 IAM 覆盖 AuthorityLoader 回源 DB 的逻辑

公共模块默认实现为 `RedisAuthorityLoader`（只读 Redis，不回源，失败降级为空权限）。IAM 提供 `IamAuthorityLoader`：

- 标注 `@Component` 与 `@Primary`，权限加载时使用 IAM 实现；公共自动装配在已存在 `AuthorityLoader` 时不再创建默认 Bean。
- 加载流程：
  1. 从 `LoginUser` 取 `sessionId`；为空直接返回空集。
  2. 由 `PermissionScopeFactory.resolve(...)` 按 `platformMemberId` / `shopId` / `tenantId` 推导工作空间作用域。
  3. 调用 `PermissionAppService.loadAuthorities(sessionId, scope)`。
  4. `PermissionAppService` 先查 `RedisPermissionCache`，key 为 `iam:perm:{version}:{sessionId}:{WORKSPACE}:{tenantId}:{memberId}:{platformMemberId}`。
  5. 缓存未命中时由 `PermissionResolver` 回源数据库：
     - 平台空间：`platform_member_role` → 平台角色 → `role_permission`
     - 租户/店铺空间：`member_role` → 对应作用域角色 → `role_permission`
  6. 解析结果回填 Redis，TTL 为 `iam.permission.cache-ttl-seconds`（默认 `300` 秒）。
- 权限变更（角色权限增量更新、成员角色分配）调用 `PermissionCache.invalidateAll()`，通过 `INCR iam:perm:version` 使全部旧版本缓存失效。

## 3. 公共约定

### 3.1 Base URL

| 访问方式 | Base URL |
| --- | --- |
| 直连 IAM | `http://localhost:8082` |
| 经网关 | `http://localhost:8081/api/iam` |

下文接口路径均以 Controller 中的 `/v1/...` 为准；经网关访问时在路径前加 `/api/iam`。

### 3.2 统一响应结构 `Result<T>`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `code` | Integer | 业务码；成功固定 `200` |
| `msg` | String | 提示信息；成功固定 `success` |
| `data` | T | 业务数据，可能为空 |

### 3.3 分页参数与响应

分页查询参数统一为：

| 参数 | 类型 | 必填 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| `page` | int | 否 | `1` | 页码，小于 1 归一为 1 |
| `size` | int | 否 | `20` | 每页条数，小于 1 归一为 20，最大 200 |

分页响应 `PageResult<T>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `records` | List<T> | 当前页数据 |
| `total` | long | 总条数 |
| `page` | long | 当前页码 |
| `size` | long | 每页条数 |

### 3.4 时间与金额格式

- `LocalDateTime`：`yyyy-MM-dd HH:mm:ss`
- `LocalDate`：`yyyy-MM-dd`
- `LocalTime`：`HH:mm:ss`
- IAM 接口不包含金额字段。

### 3.5 错误码表

`ErrorCode.httpStatus()` 按错误码码段推导 HTTP 状态：`400/401/403/404/409/429/500` 段分别对应同名 HTTP 状态，其余码段默认 `400`。因此 `402xx`、`410xx`、`420xx` 等业务码虽然语义上属于认证类，HTTP 状态仍为 `400`。

#### 3.5.1 通用错误码（`common-contract` 的 `ErrorCodes`）

| 业务码 | 枚举 | 消息 | HTTP |
| --- | --- | --- | --- |
| 40000 | `PARAM_INVALID` | 参数校验失败 | 400 |
| 40001 | `TENANT_REQUIRED` | 缺少租户上下文 | 400 |
| 40100 | `UNAUTHORIZED` | 未登录或登录已过期 | 401 |
| 40300 | `FORBIDDEN` | 无访问权限 | 403 |
| 40400 | `NOT_FOUND` | 资源不存在 | 404 |
| 40900 | `CONFLICT` | 数据冲突 | 409 |
| 42900 | `TOO_MANY_REQUESTS` | 请求过于频繁 | 429 |
| 50000 | `SYSTEM_ERROR` | 系统繁忙，请稍后再试 | 500 |

#### 3.5.2 认证错误码（`AuthErrorCode`）

| 业务码 | 枚举 | 消息 | HTTP |
| --- | --- | --- | --- |
| 40001 | `LOGIN_FAILED` | 账号或密码错误 | 400 |
| 40101 | `ACCOUNT_LOCKED` | 账号已被锁定，请联系管理员 | 401 |
| 40102 | `ACCOUNT_DISABLED` | 账号已被禁用 | 401 |
| 40103 | `ACCOUNT_EXPIRED` | 账号已过期 | 401 |
| 40104 | `ACCOUNT_NOT_ACTIVATED` | 账号尚未激活 | 401 |
| 40105 | `ACCOUNT_NOT_LOGIN_ALLOWED` | 当前账号不可登录 | 401 |
| 40100 | `NOT_AUTHENTICATED` | 未登录或登录已过期 | 401 |
| 40201 | `TOKEN_EXPIRED` | 登录已过期，请重新登录 | 400 |
| 40202 | `TOKEN_INVALID` | 登录凭证无效 | 400 |
| 40203 | `TOKEN_PURPOSE_INVALID` | 凭证用途不合法 | 400 |
| 40204 | `SESSION_INVALID` | 会话不存在或已失效 | 400 |
| 40205 | `REFRESH_TOKEN_REUSED` | 刷新凭证已失效，疑似重放 | 400 |
| 40206 | `REFRESH_BUSY` | 刷新请求处理中，请稍后重试 | 400 |
| 40300 | `PERMISSION_DENIED` | 无操作权限 | 403 |
| 41001 | `PASSWORD_MISMATCH` | 原密码错误 | 400 |
| 41002 | `PASSWORD_SAME_AS_OLD` | 新密码不能与原密码相同 | 400 |
| 41003 | `USER_NOT_FOUND` | 用户不存在 | 400 |

#### 3.5.3 用户错误码（`UserErrorCode`）

| 业务码 | 枚举 | 消息 | HTTP |
| --- | --- | --- | --- |
| 42001 | `USERNAME_EXISTS` | 用户名已存在 | 400 |
| 42002 | `MOBILE_ALREADY_BOUND` | 手机号已绑定其他账号 | 400 |
| 42003 | `EMAIL_ALREADY_BOUND` | 邮箱已绑定其他账号 | 400 |
| 42004 | `VERIFICATION_CODE_INVALID` | 验证码错误或已过期 | 400 |
| 42005 | `VERIFICATION_CODE_TOO_FREQUENT` | 验证码发送过于频繁，请稍后再试 | 400 |
| 42006 | `IDENTITY_NOT_BOUND` | 该身份尚未绑定 | 400 |
| 42007 | `LAST_IDENTITY_CANNOT_UNBIND` | 至少需保留一种已验证的手机号或邮箱 | 400 |
| 42008 | `UNSUPPORTED_ACCOUNT_TYPE` | 不支持的账号类型 | 400 |
| 42009 | `ACCOUNT_NOT_FOUND` | 账号不存在 | 400 |
| 42010 | `PASSWORD_SAME_AS_OLD` | 新密码不能与原密码相同 | 400 |
| 42011 | `INVALID_IDENTITY_FORMAT` | 手机号或邮箱格式不正确 | 400 |
| 42012 | `PROFILE_UPDATE_INVALID` | 资料更新内容不合法 | 400 |

#### 3.5.4 消费者错误码（`CustomerErrorCode`）

| 业务码 | 枚举 | 消息 | HTTP |
| --- | --- | --- | --- |
| 40350 | `CUSTOMER_UNAVAILABLE` | 消费者身份已禁用 | 403 |
| 40450 | `CUSTOMER_NOT_FOUND` | 消费者身份不存在 | 404 |
| 40950 | `CUSTOMER_ALREADY_EXISTS` | 该账号已具备消费者身份 | 409 |
| 40951 | `CUSTOMER_SPACE_SWITCH_BUSY` | 空间切换处理中，请稍后重试 | 409 |

#### 3.5.5 租户错误码（`TenancyErrorCode`）

| 业务码 | 枚举 | 消息 | HTTP |
| --- | --- | --- | --- |
| 40030 | `TENANCY_REQUEST_INVALID` | 租户/店铺/成员操作参数不合法 | 400 |
| 40330 | `TENANT_UNAVAILABLE` | 租户已冻结、关闭或过期 | 403 |
| 40331 | `SHOP_UNAVAILABLE` | 店铺已停用 | 403 |
| 40332 | `SHOP_NOT_IN_TENANT` | 店铺不属于该租户 | 403 |
| 40333 | `MEMBER_UNAVAILABLE` | 成员已停用或已移除 | 403 |
| 40334 | `USER_ACCOUNT_UNAVAILABLE` | 用户账号不存在或不可用 | 403 |
| 40335 | `TENANCY_ACCESS_DENIED` | 无权访问该租户或店铺数据 | 403 |
| 40430 | `TENANT_NOT_FOUND` | 租户不存在 | 404 |
| 40431 | `SHOP_NOT_FOUND` | 店铺不存在 | 404 |
| 40432 | `MEMBER_NOT_FOUND` | 成员不存在 | 404 |
| 40930 | `TENANT_CODE_DUPLICATED` | 租户编码已存在 | 409 |
| 40931 | `SHOP_CODE_DUPLICATED` | 该租户下店铺编码已存在 | 409 |
| 40932 | `MEMBER_ALREADY_EXISTS` | 该用户已是此范围成员 | 409 |

#### 3.5.6 权限错误码（`PermissionErrorCode`）

| 业务码 | 枚举 | 消息 | HTTP |
| --- | --- | --- | --- |
| 40021 | `PERMISSION_REQUEST_INVALID` | 权限操作参数不合法 | 400 |
| 40320 | `ROLE_ACCESS_DENIED` | 无权操作该角色 | 403 |
| 40321 | `ROLE_SCOPE_MISMATCH` | 角色作用域与当前工作空间不匹配 | 403 |
| 40322 | `TENANT_MEMBER_UNAVAILABLE` | 租户成员不存在或已停用 | 403 |
| 40323 | `PLATFORM_MEMBER_UNAVAILABLE` | 平台成员不存在或已停用 | 403 |
| 40420 | `ROLE_NOT_FOUND` | 角色不存在 | 404 |
| 40421 | `PERMISSION_NOT_FOUND` | 权限不存在 | 404 |

#### 3.5.7 平台错误码（`PlatformErrorCode`）

| 业务码 | 枚举 | 消息 | HTTP |
| --- | --- | --- | --- |
| 40040 | `PLATFORM_REQUEST_INVALID` | 平台管理操作参数不合法 | 400 |
| 40340 | `PLATFORM_ACCESS_DENIED` | 无权访问平台管理数据 | 403 |
| 40341 | `PLATFORM_MEMBER_UNAVAILABLE` | 平台成员已禁用 | 403 |
| 40342 | `PLATFORM_USER_UNAVAILABLE` | 用户账号不存在或不可用 | 403 |
| 40440 | `PLATFORM_MEMBER_NOT_FOUND` | 平台成员不存在 | 404 |
| 40940 | `PLATFORM_MEMBER_ALREADY_EXISTS` | 该用户已是平台成员 | 409 |

#### 3.5.8 工作空间错误码（`WorkspaceErrorCode`）

| 业务码 | 枚举 | 消息 | HTTP |
| --- | --- | --- | --- |
| 40010 | `WORKSPACE_SELECTION_INVALID` | 工作空间选择参数不合法 | 400 |
| 40310 | `WORKSPACE_ACCESS_DENIED` | 无权进入该工作空间 | 403 |
| 40311 | `WORKSPACE_MEMBER_DISABLED` | 成员已停用或已被移除 | 403 |
| 40312 | `WORKSPACE_TENANT_UNAVAILABLE` | 租户已冻结、注销或已过期 | 403 |
| 40313 | `WORKSPACE_SHOP_UNAVAILABLE` | 店铺已停用 | 403 |
| 40314 | `WORKSPACE_PLATFORM_UNAVAILABLE` | 无平台管理权限 | 403 |
| 40910 | `WORKSPACE_SWITCH_BUSY` | 工作空间切换处理中，请稍后重试 | 409 |

## 4. 接口总表

共 49 个接口，来自 13 个 Controller。

### 4.1 认证

| 方法 | 路径 | 说明 | 所需权限码 |
| --- | --- | --- | --- |
| POST | `/v1/auth/login` | 用户登录（白名单） | 无 |
| POST | `/v1/auth/refresh` | 刷新 Token（白名单） | 无 |
| POST | `/v1/auth/logout` | 退出登录 | 仅需登录 |
| PUT | `/v1/auth/password` | 修改密码 | 仅需登录 |
| GET | `/v1/auth/sessions` | 当前用户会话列表 | 仅需登录 |
| DELETE | `/v1/auth/sessions/{sessionId}` | 踢出指定会话 | 仅需登录 |

### 4.2 用户与账号

| 方法 | 路径 | 说明 | 所需权限码 |
| --- | --- | --- | --- |
| POST | `/v1/user/register` | 账号注册（白名单） | 无 |
| POST | `/v1/user/password/reset` | 密码重置（白名单） | 无 |
| POST | `/v1/user/verification-code` | 发送验证码（白名单） | 无 |
| GET | `/v1/user/me` | 当前登录用户信息 | 仅需登录 |
| GET | `/v1/user/profile` | 本人资料 | 仅需登录 |
| GET | `/v1/user/profile/{userId}` | 他人公开资料 | 仅需登录 |
| PUT | `/v1/user/profile` | 修改昵称/头像 | 仅需登录 |
| POST | `/v1/user/identity/bind` | 绑定手机号/邮箱 | 仅需登录 |
| DELETE | `/v1/user/identity/{identityType}` | 解绑手机号/邮箱 | 仅需登录 |

### 4.3 客户

| 方法 | 路径 | 说明 | 所需权限码 |
| --- | --- | --- | --- |
| POST | `/v1/customer/register` | 消费者注册（白名单） | 无 |
| GET | `/v1/customer/profile` | 消费者个人资料 | 仅需登录 |
| PUT | `/v1/customer/profile` | 修改消费者昵称/头像 | 仅需登录 |
| GET | `/v1/customer/identities` | 消费者已绑定身份 | 仅需登录 |
| POST | `/v1/customer/space/switch` | 切换消费者租户/店铺空间 | 仅需登录 |
| GET | `/v1/customer/space/current` | 当前消费者空间 | 仅需登录 |
| POST | `/v1/customer/space/leave` | 离开当前消费者空间（幂等） | 仅需登录 |

### 4.4 租户

| 方法 | 路径 | 说明 | 所需权限码 |
| --- | --- | --- | --- |
| GET | `/v1/tenants` | 租户分页查询 | `iam:tenant:list` |
| GET | `/v1/tenants/{tenantId}` | 租户详情 | `iam:tenant:read` |
| POST | `/v1/tenants` | 创建租户 | `iam:tenant:create` |
| PATCH | `/v1/tenants/{tenantId}/status` | 租户状态变更 | `iam:tenant:status` |

### 4.5 店铺

| 方法 | 路径 | 说明 | 所需权限码 |
| --- | --- | --- | --- |
| GET | `/v1/shops` | 店铺分页查询 | `iam:shop:list` |
| GET | `/v1/shops/{shopId}` | 店铺详情 | `iam:shop:read` |
| POST | `/v1/shops` | 创建店铺 | `iam:shop:create` |
| PATCH | `/v1/shops/{shopId}/status` | 店铺状态变更 | `iam:shop:status` |

### 4.6 租户成员

| 方法 | 路径 | 说明 | 所需权限码 |
| --- | --- | --- | --- |
| GET | `/v1/tenant-members` | 成员分页查询 | `iam:member:list` |
| POST | `/v1/tenant-members` | 成员加入 | `iam:member:add` |
| PATCH | `/v1/tenant-members/{memberId}/status` | 成员禁用/启用 | `iam:member:status` |
| DELETE | `/v1/tenant-members/{memberId}` | 成员移除 | `iam:member:remove` |

### 4.7 平台成员

| 方法 | 路径 | 说明 | 所需权限码 |
| --- | --- | --- | --- |
| GET | `/v1/platform-members` | 平台成员分页查询 | `iam:platform:member:list` |
| GET | `/v1/platform-members/{platformMemberId}` | 平台成员详情（含已分配平台角色） | `iam:platform:member:read` |
| POST | `/v1/platform-members` | 创建平台成员（已有账号提拔） | `iam:platform:member:create` |
| PATCH | `/v1/platform-members/{platformMemberId}/status` | 平台成员禁用/启用 | `iam:platform:member:status` |

### 4.8 工作区

| 方法 | 路径 | 说明 | 所需权限码 |
| --- | --- | --- | --- |
| GET | `/v1/workspaces` | 我可见的工作空间列表 | 仅需登录 |
| GET | `/v1/workspaces/current` | 当前工作空间 | 仅需登录 |
| POST | `/v1/workspaces/switch` | 切换工作空间（重新签发 Token） | 仅需登录 |

### 4.9 角色

| 方法 | 路径 | 说明 | 所需权限码 |
| --- | --- | --- | --- |
| GET | `/v1/roles` | 当前工作空间下的角色列表 | `iam:role:list` |
| GET | `/v1/roles/{roleId}` | 角色详情（含已关联权限） | `iam:role:read` |
| PATCH | `/v1/roles/{roleId}/permissions` | 角色-权限增量关联 | `iam:role:permission:update` |

### 4.10 权限

| 方法 | 路径 | 说明 | 所需权限码 |
| --- | --- | --- | --- |
| GET | `/v1/permissions` | 权限字典 | `iam:permission:list` |
| GET | `/v1/permissions/me` | 当前用户权限 | 仅需登录 |
| POST | `/v1/permissions/refresh` | 刷新当前会话权限缓存 | 仅需登录 |

### 4.11 角色分配

| 方法 | 路径 | 说明 | 所需权限码 |
| --- | --- | --- | --- |
| PUT | `/v1/tenant-members/{memberId}/roles` | 租户成员角色分配（全量覆盖） | `iam:member:role:assign` |
| PUT | `/v1/platform-members/{platformMemberId}/roles` | 平台成员角色分配（全量覆盖） | `iam:platform:role:assign` |

## 5. 接口详情

### 5.1 AuthController（`/v1/auth`）

#### 5.1.1 POST `/v1/auth/login`

用户密码登录。白名单接口，无需 Token。

请求体 `LoginRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `account` | String | 是 | 账号 |
| `accountType` | AccountType | 是 | `USERNAME` / `MOBILE` / `EMAIL` |
| `password` | String | 是 | 密码 |
| `clientType` | ClientType | 是 | `PC_WEB` / `H5` / `ANDROID` / `IOS` / `MINI_PROGRAM` |
| `deviceId` | String | 否 | 设备 ID |
| `deviceName` | String | 否 | 设备名称 |

响应 `Result<LoginResponse>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `userInfo` | LoginUserInfo | 登录用户信息 |
| `tokenInfo` | TokenInfo | 访问令牌与刷新令牌 |

`LoginUserInfo`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `userId` | Long | 用户 ID |
| `username` | String | 用户名 |
| `nickname` | String | 昵称 |
| `avatarUrl` | String | 头像地址 |
| `userTypes` | List<UserType> | 身份集合：`CUSTOMER` / `TENANT_MEMBER` / `PLATFORM_MEMBER` |
| `workspaceRequired` | Boolean | 是否需要选择工作空间；存在平台或租户身份时为 `true` |

`TokenInfo`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `accessToken` | String | 访问令牌 |
| `refreshToken` | String | 刷新令牌 |
| `tokenType` | String | 固定 `Bearer` |
| `expiresIn` | Long | Access Token 有效期（秒） |
| `refreshExpiresIn` | Long | Refresh Token 有效期（秒） |

错误场景：

- 参数校验失败：`40000`
- 账号不存在、密码错误或其他认证异常：`40001`（统一模糊提示，防账号枚举）
- 账号状态不可登录：`40102`（`AccountAuthenticationProvider` 统一抛 `DisabledException`，登录侧映射为 `DISABLED`）
- Redis Session 写入失败等运行时异常：失败后撤销刚创建的会话，异常按全局处理。

#### 5.1.2 POST `/v1/auth/refresh`

刷新 Token。白名单接口。

请求体 `RefreshTokenRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `refreshToken` | String | 是 | 刷新令牌 |

响应 `Result<TokenInfo>`，结构同上。

错误场景：

- 参数为空：`40000`
- Token 过期：`40201`
- Token 非法：`40202`
- Token 用途不是 `REFRESH`：`40203`
- 会话不存在、已撤销、已过期或用户不匹配：`40204`
- Refresh Token 与哈希不匹配（重放）：`40205`，同时撤销整个会话
- 同一会话并发刷新抢锁失败：`40206`

#### 5.1.3 POST `/v1/auth/logout`

退出登录。需登录。

请求体 `LogoutRequest`（可省略；省略时按默认值构造）：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `logoutType` | LogoutType | 否 | `CURRENT_DEVICE`（默认）/ `ALL_DEVICES` |

响应 `Result<Void>`。

错误场景：

- 未登录：`40100`
- 会话缺失：`40100`（`SecurityPrincipalHolder` 兜底）

#### 5.1.4 PUT `/v1/auth/password`

修改密码。需登录。成功后保留当前会话，撤销其他所有设备会话。

请求体 `ChangePasswordRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `oldPassword` | String | 是 | 原密码 |
| `newPassword` | String | 是 | 新密码，长度 8~64 |

响应 `Result<Void>`。

错误场景：

- 参数为空或新密码长度不合法：`40000`
- 新旧密码相同：`41002`
- 用户不存在：`41003`
- 原密码错误：`41001`

#### 5.1.5 GET `/v1/auth/sessions`

当前用户登录设备/会话列表。需登录。

请求参数：无。

响应 `Result<List<SessionInfo>>`，按 `lastActiveAt` 倒序：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `sessionId` | String | 会话 ID |
| `clientType` | String | 客户端类型 |
| `deviceId` | String | 设备 ID |
| `deviceName` | String | 设备名称 |
| `loginIp` | String | 登录 IP |
| `userAgent` | String | User-Agent |
| `createdAt` | LocalDateTime | 创建时间 |
| `lastActiveAt` | LocalDateTime | 最后活跃时间 |
| `expiresAt` | LocalDateTime | 过期时间 |
| `current` | Boolean | 是否为当前会话 |

错误场景：未登录 `40100`。

#### 5.1.6 DELETE `/v1/auth/sessions/{sessionId}`

踢出指定设备/会话。需登录，只能踢出当前用户自己的会话。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `sessionId` | String | 是 | 会话 ID |

响应 `Result<Void>`。

错误场景：

- 会话不存在、已撤销、已过期或不属于当前用户：`40204`
- 未登录：`40100`

### 5.2 SessionController 补充说明

`SessionController` 与 `AuthController` 共用类级路径 `/v1/auth`，其上 5 个接口已在上节列出。除 `/v1/auth/refresh` 外，其余接口均受 JWT + Redis Session 保护。

### 5.3 UserController（`/v1/user`）

#### 5.3.1 GET `/v1/user/me`

当前登录用户信息。需登录。

请求参数：无。

响应 `Result<CurrentUserInfo>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `userId` | Long | 用户 ID |
| `username` | String | 用户名 |
| `nickname` | String | 昵称 |
| `avatarUrl` | String | 头像地址 |
| `status` | Integer | 账号状态（含义以代码为准） |
| `lastLoginAt` | LocalDateTime | 最后登录时间 |
| `createdAt` | LocalDateTime | 创建时间 |
| `identities` | List<IdentityInfo> | 已绑定身份（脱敏） |

`IdentityInfo`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `identityType` | IdentityType | `MOBILE` / `EMAIL` |
| `maskedValue` | String | 脱敏值，如 `138****8000` / `a***@qq.com` |
| `verifiedAt` | LocalDateTime | 验证时间 |

错误场景：未登录 `40100`；账号不存在 `42009`。

#### 5.3.2 GET `/v1/user/profile`

本人资料。需登录。

响应 `Result<UserProfileInfo>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `userId` | Long | 用户 ID |
| `username` | String | 用户名 |
| `nickname` | String | 昵称 |
| `avatarUrl` | String | 头像地址 |
| `createdAt` | LocalDateTime | 创建时间 |

错误场景：未登录 `40100`；账号不存在 `42009`。

#### 5.3.3 GET `/v1/user/profile/{userId}`

他人公开资料。需登录。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `userId` | Long | 是 | 目标用户 ID |

响应 `Result<PublicUserProfile>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `userId` | Long | 用户 ID |
| `nickname` | String | 昵称 |
| `avatarUrl` | String | 头像地址 |

错误场景：未登录 `40100`；目标账号不存在 `42009`。

#### 5.3.4 PUT `/v1/user/profile`

修改本人昵称/头像，仅更新非空字段。需登录。

请求体 `UpdateProfileRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `nickname` | String | 否 | 昵称，1~64 字符 |
| `avatarUrl` | String | 否 | 头像地址，最长 512，需匹配 `^https?://.+$` |

响应 `Result<Void>`。

错误场景：

- 参数校验失败：`40000`
- 两个字段都为空、或去空格后为空：`42012`
- 账号不存在：`42009`

#### 5.3.5 POST `/v1/user/identity/bind`

绑定手机号/邮箱。需登录。

请求体 `BindIdentityRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `identityType` | IdentityType | 是 | `MOBILE` / `EMAIL` |
| `identityValue` | String | 是 | 手机号或邮箱 |
| `verificationCode` | String | 是 | 验证码 |

响应 `Result<IdentityInfo>`，结构见 5.3.1。

错误场景：

- 参数校验失败：`40000`
- 手机号/邮箱格式不正确：`42011`
- 该身份已被绑定：`42002`（手机号）/ `42003`（邮箱）
- 验证码错误或过期：`42004`
- 账号不存在：`42009`

#### 5.3.6 DELETE `/v1/user/identity/{identityType}`

解绑手机号/邮箱。需登录。接口使用 DELETE 方法但要求请求体。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `identityType` | IdentityType | 是 | `MOBILE` / `EMAIL` |
| body | `verificationCode` | String | 是 | 验证码（`UnbindIdentityRequest`） |

响应 `Result<Void>`。

错误场景：

- 参数校验失败：`40000`
- 该身份尚未绑定：`42006`
- 仅剩一种已验证身份：`42007`
- 验证码错误或过期：`42004`
- 账号不存在：`42009`

### 5.4 AccountController（`/v1/user`）

#### 5.4.1 POST `/v1/user/register`

账号注册。白名单接口。

请求体 `RegisterRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `username` | String | 是 | 4~64 位字母、数字或下划线，正则 `^[A-Za-z0-9_]{4,64}$` |
| `password` | String | 是 | 8~64 位且同时包含字母和数字 |
| `nickname` | String | 否 | 昵称，最长 64 |
| `mobile` | String | 是 | 手机号，正则 `^1[3-9]\d{9}$` |
| `verificationCode` | String | 是 | 短信验证码 |

响应 `Result<RegisterResponse>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `userId` | Long | 用户 ID |
| `username` | String | 用户名 |

错误场景：

- 参数校验失败：`40000`
- 用户名已存在：`42001`
- 手机号已绑定其他账号：`42002`
- 验证码错误或过期：`42004`

#### 5.4.2 POST `/v1/user/password/reset`

密码重置。白名单接口。重置成功后撤销该用户全部会话。

请求体 `ResetPasswordRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `accountType` | AccountType | 是 | 仅支持 `MOBILE` / `EMAIL` |
| `account` | String | 是 | 手机号或邮箱 |
| `verificationCode` | String | 是 | 验证码 |
| `newPassword` | String | 是 | 8~64 位且同时包含字母和数字 |

响应 `Result<Void>`。

错误场景：

- 参数校验失败：`40000`
- 账号类型不是 MOBILE / EMAIL：`42008`
- 手机号/邮箱格式不正确：`42011`
- 验证码错误或过期：`42004`
- 账号不存在：`42009`
- 新密码与原密码相同：`42010`

#### 5.4.3 POST `/v1/user/verification-code`

发送验证码。白名单接口。

请求体 `SendVerificationCodeRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `scene` | VerificationScene | 是 | `REGISTER` / `RESET_PASSWORD` / `BIND_IDENTITY` / `UNBIND_IDENTITY` |
| `targetType` | IdentityType | 是 | `MOBILE` / `EMAIL` |
| `target` | String | 是 | 手机号或邮箱 |

响应 `Result<VerificationCodeResponse>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `sent` | boolean | 是否已发送 |
| `debugCode` | String | 调试用验证码，仅 `iam.verification.expose-code=true` 时返回 |
| `expireSeconds` | long | 有效期（秒） |

错误场景：

- 参数校验失败：`40000`
- 手机号/邮箱格式不正确：`42011`
- 注册场景目标已被绑定：`42002` / `42003`
- 发送过于频繁：`42005`

补充：`RESET_PASSWORD` 场景下目标账号不存在时静默返回成功，`sent=false`，用于防账号枚举。

### 5.5 CustomerController（`/v1/customer`）

#### 5.5.1 POST `/v1/customer/register`

消费者注册。白名单接口。内部先执行通用账号注册，再写入消费者身份。

请求体 `RegisterRequest`，字段与 5.4.1 相同。

响应 `Result<CustomerRegisterResponse>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `customerId` | Long | 消费者 ID |
| `userId` | Long | 用户 ID |
| `username` | String | 用户名 |

错误场景：

- 参数校验失败：`40000`
- 用户名/手机号冲突：`42001` / `42002`
- 验证码错误：`42004`
- 该账号已具备消费者身份：`40950`

#### 5.5.2 GET `/v1/customer/profile`

消费者个人资料。需登录，不要求选择工作空间。

响应 `Result<CustomerProfileInfo>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `customerId` | Long | 消费者 ID |
| `account` | CurrentUserInfo | 账号资料，结构见 5.3.1 |

错误场景：

- 未登录：`40100`
- 消费者身份不存在：`40450`
- 消费者身份已禁用：`40350`

#### 5.5.3 PUT `/v1/customer/profile`

修改消费者昵称/头像。需登录。

请求体 `UpdateProfileRequest`，字段与 5.3.4 相同。

响应 `Result<Void>`。

错误场景：

- 参数校验失败：`40000`
- 消费者身份不存在：`40450`
- 消费者身份已禁用：`40350`
- 资料更新内容不合法：`42012`

#### 5.5.4 GET `/v1/customer/identities`

消费者已绑定身份。需登录。

响应 `Result<List<IdentityInfo>>`，结构见 5.3.1。

错误场景：

- 未登录：`40100`
- 消费者身份不存在：`40450`
- 消费者身份已禁用：`40350`

### 5.5A CustomerSpaceController（`/v1/customer/space`）

消费者空间上下文协议，与租户/店铺/平台管理员工作空间（5.10）**完全独立**：

- 不重签 Token、不修改 JWT claims、不写 `AuthSession` 的租户字段；
- 上下文仅存 Redis：`iam:consumer:space:{sessionId}`（String JSON），TTL 与 Refresh 有效期一致（7 天），每次切换重置；
- 上下文与会话一一关联：会话过期或被撤销后上下文不可用（fail-close），孤儿 key 靠 TTL 自然过期；
- 准入规则：消费者身份有效 + 租户正常未过期 + 店铺启用，不要求买家成员关系；
- 上下文固定为店铺级 `(tenantId, shopId)`，不做租户级；
- JSON 结构契约见 [common-contract](../common/common-contract.md) 的 `ConsumerSpaceContext`；下游服务通过 [common-security](../common/common-security.md) 的 `UserContext.consumerSpace()` / `requiredConsumerSpace()` 懒加载读取（首次访问才查 Redis，会话失效即不可用，缺失抛 `40003`）。

#### 5.5A.1 POST `/v1/customer/space/switch`

切换消费者租户/店铺空间。切换使用会话级分布式锁（与刷新/工作空间切换共用 `iam:lock:refresh:{sessionId}`），避免并发冲突。

请求体 `CustomerSpaceSwitchRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `tenantId` | Long | 是 | 租户 ID，大于 0 |
| `shopId` | Long | 是 | 店铺 ID，大于 0，必须归属该租户 |

响应 `Result<CustomerSpaceContextInfo>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `spaceType` | CustomerSpaceType | 固定 `SHOP` |
| `customerId` | Long | 消费者 ID |
| `userId` | Long | 用户 ID |
| `tenantId` | Long | 租户 ID |
| `tenantName` | String | 租户名称（切换时快照） |
| `shopId` | Long | 店铺 ID |
| `shopName` | String | 店铺名称（切换时快照） |
| `switchedAt` | LocalDateTime | 切换时间 |

错误场景：

- 参数校验失败（缺失或 ≤0）：`40000`
- 会话失效：`40204`
- 消费者身份不存在：`40450`
- 消费者身份已禁用：`40350`
- 店铺不存在：`40431`
- 店铺不属于该租户：`40332`
- 店铺已停用：`40331`
- 租户不存在：`40430`
- 租户已冻结、关闭或过期：`40330`
- 并发切换抢锁失败：`40951`

#### 5.5A.2 GET `/v1/customer/space/current`

当前消费者空间。无上下文或会话已失效（含孤儿上下文清理）时返回 `spaceType=NONE`，其余字段为空。

响应 `Result<CustomerSpaceContextInfo>`，结构同 5.5A.1；`spaceType=NONE` 时仅该字段有值。

错误场景：未登录 `40100`。

#### 5.5A.3 POST `/v1/customer/space/leave`

离开当前消费者空间，删除 Redis 上下文。幂等：无上下文也返回成功。

请求体：无。

响应 `Result<Void>`。

错误场景：未登录 `40100`。

### 5.6 TenantController（`/v1/tenants`）

以下接口除权限码外，还要求当前工作空间为平台空间（`platformMemberId != null`），否则返回 `40335`。

#### 5.6.1 GET `/v1/tenants`

租户分页查询。

所需权限：`iam:tenant:list`。

查询参数：

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `keyword` | String | 否 | 关键字 |
| `status` | Integer | 否 | 租户状态 |
| `page` | int | 否 | 默认 1 |
| `size` | int | 否 | 默认 20，最大 200 |

响应 `Result<PageResult<TenantInfo>>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | Long | 租户 ID |
| `tenantCode` | String | 租户编码 |
| `tenantName` | String | 租户名称 |
| `planCode` | String | 套餐编码 |
| `status` | Integer | 状态：1 正常 / 2 冻结 / 3 关闭 |
| `expiresAt` | LocalDateTime | 到期时间 |
| `createdAt` | LocalDateTime | 创建时间 |

错误场景：无权限 `40300`；非平台空间 `40335`；`status` 非法 `40030`。

#### 5.6.2 GET `/v1/tenants/{tenantId}`

租户详情。

所需权限：`iam:tenant:read`。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `tenantId` | Long | 是 | 租户 ID |

响应 `Result<TenantInfo>`，结构同上。

错误场景：无权限 `40300`；非平台空间且不是自己的租户 `40335`；租户不存在 `40430`。

#### 5.6.3 POST `/v1/tenants`

创建租户。创建后状态为 1（正常）。

所需权限：`iam:tenant:create`。

请求体 `CreateTenantRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `tenantCode` | String | 是 | 小写字母、数字、中划线，长度 3~64，正则 `^[a-z0-9][a-z0-9-]{2,63}$` |
| `tenantName` | String | 是 | 名称，最长 128 |
| `planCode` | String | 否 | 套餐编码，最长 64 |
| `expiresAt` | LocalDateTime | 否 | 到期时间，为空表示长期有效 |

响应 `Result<TenantInfo>`。

错误场景：参数校验失败 `40000`；非平台空间 `40335`；租户编码已存在 `40930`。

#### 5.6.4 PATCH `/v1/tenants/{tenantId}/status`

租户状态变更。冻结或关闭后提交事务时撤销该租户下全部会话。

所需权限：`iam:tenant:status`。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `tenantId` | Long | 是 | 租户 ID |
| body | `status` | Integer | 是 | 目标状态：1 正常 / 2 冻结 / 3 关闭 |

响应 `Result<Void>`。

错误场景：参数校验失败 `40000`；非平台空间 `40335`；租户不存在 `40430`；目标状态非法或不允许的状态迁移 `40030`。

### 5.7 ShopController（`/v1/shops`）

#### 5.7.1 GET `/v1/shops`

店铺分页查询。

所需权限：`iam:shop:list`。

查询参数：

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `tenantId` | Long | 否 | 租户 ID；平台空间按此参数查询，非平台空间强制取会话租户 |
| `keyword` | String | 否 | 关键字 |
| `status` | Integer | 否 | 店铺状态：1 正常 / 2 停用 |
| `page` | int | 否 | 默认 1 |
| `size` | int | 否 | 默认 20，最大 200 |

响应 `Result<PageResult<ShopInfo>>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | Long | 店铺 ID |
| `tenantId` | Long | 租户 ID |
| `shopCode` | String | 店铺编码 |
| `shopName` | String | 店铺名称 |
| `logoUrl` | String | Logo 地址 |
| `status` | Integer | 状态：1 正常 / 2 停用 |
| `timezone` | String | 时区 |
| `createdAt` | LocalDateTime | 创建时间 |

补充：店铺空间只返回自己店铺；`tenantId` 与会话租户不一致时返回 `40335`；`status` 非法返回 `40030`。

#### 5.7.2 GET `/v1/shops/{shopId}`

店铺详情。

所需权限：`iam:shop:read`。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `shopId` | Long | 是 | 店铺 ID |

响应 `Result<ShopInfo>`。

错误场景：无权限 `40300`；店铺不存在 `40431`；平台空间可读任意店铺，其他空间读非本租户/本店铺数据返回 `40335`。

#### 5.7.3 POST `/v1/shops`

创建店铺。创建后状态为 1（正常）。

所需权限：`iam:shop:create`。

请求体 `CreateShopRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `tenantId` | Long | 否 | 平台空间创建时必须指定；租户空间忽略该值，强制取会话租户 |
| `shopCode` | String | 是 | 小写字母、数字、中划线，长度 2~64，正则 `^[a-z0-9][a-z0-9-]{1,63}$` |
| `shopName` | String | 是 | 名称，最长 128 |
| `logoUrl` | String | 否 | Logo 地址，最长 512 |
| `timezone` | String | 否 | 时区，最长 64 |

响应 `Result<ShopInfo>`。

错误场景：参数校验失败 `40000`；店铺空间无权创建 `40335`；平台未传 `tenantId` `40030`；租户不存在 `40430`；租户不可用 `40330`；店铺编码重复 `40931`。

#### 5.7.4 PATCH `/v1/shops/{shopId}/status`

店铺状态变更。停用后提交事务时撤销该店铺下全部会话。

所需权限：`iam:shop:status`。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `shopId` | Long | 是 | 店铺 ID |
| body | `status` | Integer | 是 | 目标状态：1 正常 / 2 停用 |

响应 `Result<Void>`。

错误场景：参数校验失败 `40000`；店铺空间无权操作 `40335`；非本租户店铺 `40335`；店铺不存在 `40431`；目标状态非法 `40030`。

### 5.8 TenantMemberController（`/v1/tenant-members`）

#### 5.8.1 GET `/v1/tenant-members`

成员分页查询。

所需权限：`iam:member:list`。

查询参数：

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `tenantId` | Long | 否 | 租户 ID；平台空间按此参数，非平台空间强制取会话租户 |
| `shopId` | Long | 否 | 店铺 ID；大于 0 时校验店铺属于该租户 |
| `memberType` | Integer | 否 | 成员类型：1 买家 / 2 员工 / 3 租户管理员 |
| `status` | Integer | 否 | 状态：1 正常 / 2 停用 |
| `page` | int | 否 | 默认 1 |
| `size` | int | 否 | 默认 20，最大 200 |

响应 `Result<PageResult<TenantMemberInfo>>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | Long | 成员 ID |
| `tenantId` | Long | 租户 ID |
| `shopId` | Long | 店铺 ID；0 表示租户级成员 |
| `userId` | Long | 用户 ID |
| `username` | String | 用户名 |
| `nickname` | String | 昵称 |
| `memberType` | MemberType | `BUYER` / `STAFF` / `TENANT_ADMIN` |
| `status` | Integer | 状态 |
| `joinedAt` | LocalDateTime | 加入时间 |

错误场景：无权限 `40300`；店铺空间传入非本店铺 `shopId` `40335`；店铺不存在 `40431`；店铺不属于该租户 `40332`；`memberType`/`status` 非法 `40030`。

#### 5.8.2 POST `/v1/tenant-members`

成员加入。支持通过 `userId` 或 `identityType + identityValue` 二选一定位用户。已移除的成员会恢复成员关系。

所需权限：`iam:member:add`。

请求体 `AddTenantMemberRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `tenantId` | Long | 否 | 平台空间必填；租户空间忽略，强制取会话租户 |
| `shopId` | Long | 否 | 0 或不传表示加入租户级；大于 0 表示加入指定店铺 |
| `userId` | Long | 否 | 与身份二选一 |
| `identityType` | IdentityType | 否 | `MOBILE` / `EMAIL`，与 `identityValue` 一起使用 |
| `identityValue` | String | 否 | 手机号或邮箱 |
| `memberType` | Integer | 是 | 成员类型：1 买家 / 2 员工 / 3 租户管理员 |

校验：`userId` 与 `identityType + identityValue` 必须且只能提供一组（`@AssertTrue`）。

响应 `Result<Long>`：成员 ID。

错误场景：参数校验失败 `40000`；店铺空间无权加入 `40335`；租户不存在 `40430`；租户不可用 `40330`；店铺不属于该租户 `40332`；店铺已停用 `40331`；成员类型非法 `40030`；用户账号不存在或不可用 `40334`；已是该范围成员 `40932`。

#### 5.8.3 PATCH `/v1/tenant-members/{memberId}/status`

成员禁用/启用。禁用后提交事务时撤销该成员相关会话。

所需权限：`iam:member:status`。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `memberId` | Long | 是 | 成员 ID |
| query | `tenantId` | Long | 否 | 租户 ID；平台空间按此参数，非平台空间强制取会话租户 |
| body | `status` | Integer | 是 | 目标状态：1 正常 / 2 停用 |

响应 `Result<Void>`。

错误场景：参数校验失败 `40000`；店铺空间无权操作 `40335`；成员不存在 `40432`；成员已移除 `40333`；成员不属于该租户 `40335`；目标状态非法 `40030`。

#### 5.8.4 DELETE `/v1/tenant-members/{memberId}`

成员移除。移除后清理该成员角色并撤销相关会话；已移除则直接返回成功。

所需权限：`iam:member:remove`。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `memberId` | Long | 是 | 成员 ID |
| query | `tenantId` | Long | 否 | 租户 ID；平台空间按此参数，非平台空间强制取会话租户 |

响应 `Result<Void>`。

错误场景：无权限 `40300`；店铺空间无权操作 `40335`；成员不存在 `40432`；成员已移除 `40333`；成员不属于该租户 `40335`。

### 5.9 PlatformMemberController（`/v1/platform-members`）

以下接口要求当前工作空间为平台空间（`platformMemberId != null`），否则返回 `40340`。

#### 5.9.1 GET `/v1/platform-members`

平台成员分页查询。

所需权限：`iam:platform:member:list`。

查询参数：

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `keyword` | String | 否 | 关键字 |
| `status` | Integer | 否 | 状态：1 正常 / 2 停用 |
| `page` | int | 否 | 默认 1 |
| `size` | int | 否 | 默认 20，最大 200 |

响应 `Result<PageResult<PlatformMemberInfo>>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | Long | 平台成员 ID |
| `userId` | Long | 用户 ID |
| `username` | String | 用户名 |
| `nickname` | String | 昵称 |
| `status` | Integer | 状态 |
| `createdAt` | LocalDateTime | 创建时间 |
| `roles` | List<RoleInfo> | 已分配平台角色，仅详情接口返回 |

错误场景：无权限 `40300`；非平台空间 `40340`；`status` 非法 `40040`。

#### 5.9.2 GET `/v1/platform-members/{platformMemberId}`

平台成员详情（含已分配平台角色）。

所需权限：`iam:platform:member:read`。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `platformMemberId` | Long | 是 | 平台成员 ID |

响应 `Result<PlatformMemberInfo>`，`roles` 字段此时有值。

错误场景：无权限 `40300`；非平台空间 `40340`；平台成员不存在 `40440`。

#### 5.9.3 POST `/v1/platform-members`

创建平台成员（把已有全局账号提拔为平台成员）。支持 `userId` 或 `identityType + identityValue` 二选一。

所需权限：`iam:platform:member:create`。

请求体 `CreatePlatformMemberRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `userId` | Long | 否 | 与身份二选一 |
| `identityType` | IdentityType | 否 | `MOBILE` / `EMAIL` |
| `identityValue` | String | 否 | 手机号或邮箱 |

校验：`userId` 与 `identityType + identityValue` 必须且只能提供一组（`@AssertTrue`）。

响应 `Result<PlatformMemberInfo>`。

错误场景：参数校验失败 `40000`；非平台空间 `40340`；用户账号不存在或不可用 `40342`；该用户已是平台成员 `40940`。

#### 5.9.4 PATCH `/v1/platform-members/{platformMemberId}/status`

平台成员禁用/启用。禁用后提交事务时撤销该成员相关会话。

所需权限：`iam:platform:member:status`。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `platformMemberId` | Long | 是 | 平台成员 ID |
| body | `status` | Integer | 是 | 目标状态：1 正常 / 2 停用 |

响应 `Result<Void>`。

错误场景：参数校验失败 `40000`；非平台空间 `40340`；平台成员不存在 `40440`；目标状态非法 `40040`。

### 5.10 WorkspaceController（`/v1/workspaces`）

#### 5.10.1 GET `/v1/workspaces`

我可见的工作空间列表。需登录。

响应 `Result<List<WorkspaceInfo>>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `workspaceType` | WorkspaceType | `NONE` / `TENANT` / `SHOP` / `PLATFORM` |
| `tenantId` | Long | 租户 ID |
| `tenantName` | String | 租户名称 |
| `shopId` | Long | 店铺 ID；0 表示租户级工作空间 |
| `shopName` | String | 店铺名称 |
| `memberId` | Long | 对应 `tenant_member.id` |
| `memberType` | Integer | 成员类型 |
| `platformMemberId` | Long | 对应 `platform_member.id`，仅平台工作空间有值 |

错误场景：未登录 `40100`。

#### 5.10.2 GET `/v1/workspaces/current`

当前工作空间。需登录。会话未选择或已失效时返回 `workspaceType=NONE`。

响应 `Result<WorkspaceInfo>`。

错误场景：未登录 `40100`；会话不存在/已撤销/已过期/用户不匹配 `40204`。

#### 5.10.3 POST `/v1/workspaces/switch`

切换工作空间并重新签发 Access/Refresh Token。切换使用会话级分布式锁，避免并发冲突。

请求体 `SwitchWorkspaceRequest`：

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `workspaceType` | WorkspaceType | 是 | `TENANT` / `SHOP` / `PLATFORM`；不允许 `NONE` |
| `tenantId` | Long | 否 | `TENANT`、`SHOP` 必填 |
| `shopId` | Long | 否 | `SHOP` 必填 |

响应 `Result<SwitchWorkspaceResponse>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `workspace` | WorkspaceInfo | 切换后的工作空间 |
| `tokenInfo` | TokenInfo | 重新签发的 Token |

错误场景：

- 参数校验失败或 `workspaceType` 为 `NONE`：`40010`
- 租户/店铺/平台参数不完整：`40010`
- 无该工作空间成员关系：`40310`
- 成员已停用或已移除：`40311`
- 租户不可用：`40312`
- 店铺不可用：`40313`
- 平台成员无合规平台角色：`40314`
- 会话失效：`40204`
- 并发切换抢锁失败：`40910`

### 5.11 RoleController（`/v1/roles`）

#### 5.11.1 GET `/v1/roles`

当前工作空间下的可管理角色列表。工作空间为空时返回空列表。

所需权限：`iam:role:list`。

响应 `Result<List<RoleInfo>>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | Long | 角色 ID |
| `tenantId` | Long | 租户 ID |
| `roleCode` | String | 角色编码 |
| `roleName` | String | 角色名称 |
| `scopeType` | RoleScopeType | `PLATFORM` / `TENANT` / `SHOP` |
| `status` | Integer | 状态 |

错误场景：无权限 `40300`。

#### 5.11.2 GET `/v1/roles/{roleId}`

角色详情（含已关联权限）。

所需权限：`iam:role:read`。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `roleId` | Long | 是 | 角色 ID |

响应 `Result<RoleDetailInfo>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `role` | RoleInfo | 角色信息 |
| `permissions` | List<PermissionInfo> | 已关联权限 |

`PermissionInfo`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | Long | 权限 ID |
| `permCode` | String | 权限编码 |
| `permName` | String | 权限名称 |
| `permType` | Integer | 权限类型 |

错误场景：无权限 `40300`；角色不存在 `40420`；角色作用域与当前工作空间不匹配 `40321`；角色已禁用或无权操作 `40320`。

#### 5.11.3 PATCH `/v1/roles/{roleId}/permissions`

角色-权限增量关联（PATCH 语义）。成功后递增权限缓存版本，使全部权限缓存失效。

所需权限：`iam:role:permission:update`。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `roleId` | Long | 是 | 角色 ID |
| body | `addPermCodes` | List<String> | 否 | 新增关联的权限编码 |
| body | `removePermCodes` | List<String> | 否 | 移除关联的权限编码 |

校验：`addPermCodes` 与 `removePermCodes` 不能同时为空（`@AssertTrue`）。

响应 `Result<Void>`。

错误场景：参数校验失败 `40000`；无权限 `40300`；角色不存在 `40420`；角色作用域不匹配 `40321`；角色已禁用或无权重 `40320`；新增的权限编码不存在 `40421`。

### 5.12 PermissionController（`/v1/permissions`）

#### 5.12.1 GET `/v1/permissions`

权限字典。

所需权限：`iam:permission:list`。

响应 `Result<List<PermissionInfo>>`，结构见 5.11.2。

错误场景：无权限 `40300`。

#### 5.12.2 GET `/v1/permissions/me`

当前用户在当前工作空间下的有效权限。需登录。

响应 `Result<CurrentPermissionInfo>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `workspaceType` | WorkspaceType | 当前工作空间类型 |
| `roles` | List<RoleInfo> | 当前生效角色 |
| `permissions` | List<PermissionInfo> | 当前生效权限 |
| `permCodes` | List<String> | 权限编码列表（去重） |

错误场景：未登录 `40100`。

#### 5.12.3 POST `/v1/permissions/refresh`

刷新当前会话权限缓存并返回最新权限。需登录。

响应 `Result<CurrentPermissionInfo>`，结构同上。

错误场景：未登录 `40100`。

### 5.13 RoleAssignmentController（`/v1`）

#### 5.13.1 PUT `/v1/tenant-members/{memberId}/roles`

租户成员角色分配，全量覆盖。仅允许在租户级工作空间操作。

所需权限：`iam:member:role:assign`。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `memberId` | Long | 是 | 租户成员 ID |
| body | `roleIds` | List<Long> | 是 | 角色 ID 列表（全量覆盖） |

响应 `Result<Void>`。

错误场景：

- 参数校验失败 `40000`
- 无权限 `40300`
- 当前不是租户级工作空间：`40320`
- 租户成员不存在或已停用：`40322`
- 角色不存在：`40420`
- 角色作用域与当前工作空间不匹配：`40321`
- 角色已禁用或无权操作：`40320`

#### 5.13.2 PUT `/v1/platform-members/{platformMemberId}/roles`

平台成员角色分配，全量覆盖。仅允许在平台工作空间操作。

所需权限：`iam:platform:role:assign`。

请求参数：

| 位置 | 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| path | `platformMemberId` | Long | 是 | 平台成员 ID |
| body | `roleIds` | List<Long> | 是 | 角色 ID 列表（全量覆盖） |

响应 `Result<Void>`。

错误场景：

- 参数校验失败 `40000`
- 无权限 `40300`
- 当前不是平台工作空间：`40320`
- 平台成员不存在或已停用：`40323`
- 角色不存在：`40420`
- 角色作用域不匹配：`40321`
- 角色已禁用或无权操作：`40320`

## 6. 本地调试

### 6.1 直连 IAM 服务

1. 启动 Nacos、MySQL（`iam_db`）、Redis。
2. 启动 `iam-server`，访问 `http://localhost:8082/doc.html`。
3. 调用 `POST /v1/auth/login` 获取 `accessToken`。
4. 点击文档右上角「Authorize」（或全局安全方案 `bearerAuth`），填写 `accessToken` 的值。Knife4j 的 Authorize 输入框通常只需填 Token 本身；若实际发送缺少 `Bearer ` 前缀，可填写 `Bearer <accessToken>`。
5. 调用受保护接口时，请求头为 `Authorization: Bearer <accessToken>`。

### 6.2 经网关聚合调试

1. 先启动 IAM 服务并确认已注册到 Nacos。
2. 启动网关（端口 `8081`），访问 `http://localhost:8081/doc.html`。
3. 网关使用 knife4j `discover` 策略，按 Nacos 服务自动生成文档分组；`iam-service` 分组内可调试 IAM 接口。
4. 经网关调用时路径为 `http://localhost:8081/api/iam/v1/...`。
5. 在 Authorize 中填入登录返回的 `accessToken`，同样按 `Bearer <accessToken>` 方式携带。

### 6.3 白名单与环境注意

- 白名单接口无需 Token：登录、刷新、注册、密码重置、发送验证码、消费者注册。
- 开发环境 `iam.verification.expose-code: true`，发送验证码响应会返回 `debugCode`，便于本地注册/绑定/重置密码联调。
- 需选择工作空间的接口（租户、店铺、成员、角色、角色分配、平台成员）应先用 `/v1/workspaces/switch` 切换到对应工作空间，再携带新 Token 调用；否则可能返回 `40335`、`40340`、`40320` 等业务码。
