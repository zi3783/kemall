# 网关（gateway）

## 1. 职责与定位

`gateway` 是 Kemall 所有外部请求的统一入口，基于 Spring Cloud Gateway（WebFlux）实现，承担四类职责：

1. **路由转发**：按路径前缀把请求转发到 Nacos 中注册的微服务实例。
2. **第一重认证**：校验 JWT Access Token、校验 Redis 会话是否被吊销，并向下游注入用户上下文请求头。
3. **内部头清洗**：无论是否白名单，先剥离客户端伪造的 `X-User-Id` 等内部头，防止越权。
4. **接口文档聚合**：开发期通过 knife4j DISCOVER 模式聚合各服务 `/v3/api-docs`。

网关自身不承载业务逻辑，也不做权限点（`@PreAuthorize`）判定；权限判定由下游服务的 `common-security` 完成。

### 技术栈

| 组件 | 版本 / 说明 |
| --- | --- |
| Java | 17（生效编译级别；parent 的 `maven.compiler.release=17` 覆盖根 pom 的 source/target=21） |
| Spring Boot | 3.2.11 |
| Spring Cloud | 2023.0.3 |
| Spring Cloud Alibaba | 2023.0.3.1 |
| Web 运行时 | Spring WebFlux + Spring Cloud Gateway |
| 服务发现 | Nacos Discovery（`spring-cloud-starter-alibaba-nacos-discovery`） |
| 负载均衡 | Spring Cloud LoadBalancer |
| 会话存储 | Redis（`spring-boot-starter-data-redis-reactive`，`ReactiveStringRedisTemplate`） |
| JWT | jjwt 0.12.6，验签原语复用 `common-contract` 的 `JwtClaimsParser` |
| 文档聚合 | knife4j 4.5.0（`knife4j-gateway-spring-boot-starter`） |
| 端口 | **8081** |
| 应用名 | `gateway` |

依赖关系：`gateway` 仅依赖 `common-contract`（契约、`JwtClaimsParser`、`HeaderNames`、`Result`、`ErrorCodes`），不依赖 `common-security`（后者基于 Servlet，与 WebFlux 不兼容）。

## 2. 请求处理链路

网关只注册了一个全局过滤器 `AuthGlobalFilter`，其 `Order = Ordered.HIGHEST_PRECEDENCE + 100`，先于路由与转发执行。

```mermaid
flowchart TD
    C["客户端"] --> STRIP["剥离客户端伪造内部头<br/>X-User-Id / X-Session-Id / X-Tenant-Id<br/>X-Shop-Id / X-Member-Id / X-Platform-Member-Id"]
    STRIP --> WL{"路径命中<br/>kemall.gateway.white-list?"}
    WL -->|是| RT["Spring Cloud Gateway 路由匹配"]
    WL -->|否| AUTHZ{"Authorization 头<br/>为 Bearer 且非空?"}
    AUTHZ -->|否| U401["返回 401<br/>Result: code=40100"]
    AUTHZ -->|是| JV["GatewayJwtVerifier<br/>验签 + iss/aud + tokenPurpose=ACCESS"]
    JV -->|失败| U401
    JV --> SV{"SessionValidationService<br/>Redis 会话有效?"}
    SV -->|否| U401
    SV -->|是| INJ["注入用户上下文请求头"]
    INJ --> RT
    RT --> SP["StripPrefix 过滤"]
    SP --> LB["lb://iam-service<br/>Nacos + LoadBalancer 选实例"]
    LB --> SVC["iam-service :8082"]
    SVC --> SEC["common-security<br/>JwtAuthenticationFilter 二次验签"]
    SEC --> AUTH["SecurityFilterChain 授权"]
    AUTH -->|通过| CTRL["Controller /v1/..."]
    AUTH -->|未认证| E401["401 Result: 40100"]
    AUTH -->|无权限| E403["403 Result: 40300"]
```

说明：

- 白名单请求不注入上下文头（但伪造的内部头已被剥离）。
- 非白名单请求必须同时通过 JWT 验签与会话校验，才会注入上下文头并转发。
- 网关只输出 401；403 由下游 `common-security` 的 `KemallAccessDeniedHandler` 输出。

## 3. 鉴权细节

### 3.1 白名单匹配规则

- 匹配对象：请求 URI 的 **path**（不含 query）。
- 匹配方式：Spring `AntPathMatcher`，逐个匹配 `kemall.gateway.white-list` 中的 Ant 风格模式，任一命中即放行。
- 性能处理（不改变匹配语义）：启动期把不含通配符的模式单独存为精确集合作为 O(1) 快路径；其余路径仍按全量 Ant 模式匹配，并把 `path → 是否放行` 结果缓存在有界 `ConcurrentHashMap`（上限 1024，超限清空）中。因此 `white-list` 的改动需要重启网关才生效。
- 当前 `application.yaml` 中的白名单：

| 模式 | 用途 |
| --- | --- |
| `/api/iam/v1/auth/login` | 登录 |
| `/api/iam/v1/auth/refresh` | 刷新 Token |
| `/api/iam/v1/user/register` | 用户注册 |
| `/api/iam/v1/user/password/reset` | 重置密码 |
| `/api/iam/v1/user/verification-code` | 发送验证码 |
| `/api/iam/v1/customer/register` | 客户注册 |
| `/**/v3/api-docs`、`/**/v3/api-docs/**` | 经网关访问各服务文档（含 locator 路由） |
| `/**/doc.html`、`/**/webjars/**`、`/**/swagger-ui/**` | 各服务文档页面资源 |
| `/doc.html`、`/webjars/**`、`/v3/api-docs`、`/v3/api-docs/**`、`/swagger-ui/**` | 网关自身文档与资源 |
| `/favicon.ico` | 浏览器图标 |
| `/error` | 错误页转发 |

> 安全提示：`/**/v3/api-docs` 等模式意味着通过 locator 暴露的文档接口免鉴权，仅应存在于开发环境。

`GatewaySecurityProperties`（前缀 `kemall.gateway`）中的 `whiteList` 字段代码默认值为空列表，实际值完全由配置文件提供。

### 3.2 JWT 验签

`GatewayJwtVerifier.verifyAccessToken(token)` 的判定顺序：

1. `Authorization` 头必须以 `Bearer ` 开头（含空格），否则直接 401。
2. 委托 `common-contract` 的 `JwtClaimsParser.parse(token)`：
   - 密钥来自 `kemall.security.jwt.secret`，按 **Base64 解码**后作为 HMAC 对称密钥（与 IAM 签发方必须完全一致；当前配置长度对应 HS256）。
   - 使用 `requireIssuer(kemall.security.jwt.issuer)`、`requireAudience(kemall.security.jwt.audience)` 强校验 `iss` / `aud`；默认分别为 `iam`、`kemall-api`。
   - jjwt 解析时自动校验签名与过期时间（`exp` 过期抛 `ExpiredJwtException`）。
   - 仅做验签与 claims 提取，不判断 token 用途。
3. 网关额外强制 `tokenPurpose == ACCESS`；`REFRESH` 等其他用途一律抛 `JwtException`，返回 401。

`secret` 无代码默认值。若未配置，`JwtClaimsParser` 构造时抛 `IllegalStateException("jwt secret 未配置")`，网关启动失败。密钥必须按环境注入，禁止写入仓库。

### 3.3 会话吊销校验

`SessionValidationService.isActive(sessionId)`：

- Redis key：`iam:session:{sessionId}`（契约见 `IamSessionKeys.SESSION_PREFIX`），Redis 使用 `spring.data.redis.*` 配置。
- value 为 JSON，解析 `revoked` 字段：`revoked=true` 视为已吊销。
- 以下情况均判定为会话无效，返回 401：
  - `sessionId` 为 `null` 或空白；
  - key 不存在（已过期或被删除）；
  - JSON 中 `revoked=true`；
  - JSON 解析失败；
  - Redis 访问异常（fail-close：日志 `[GATEWAY] 会话校验失败`，拒绝请求）。
- 会话的写入、TTL 与吊销由 IAM 负责，网关只读。

### 3.4 注入的请求头

通过鉴权后，网关覆盖式写入下列请求头（`HeaderNames` 常量）：

| 请求头 | 来源 | 说明 |
| --- | --- | --- |
| `X-User-Id` | `sub`（`userId`） | 必有 |
| `X-Session-Id` | `sessionId` claim | 必有（会话校验依赖） |
| `X-Tenant-Id` | `tenantId` claim | claim 为空时不写入 |
| `X-Shop-Id` | `shopId` claim | claim 为空时不写入 |
| `X-Member-Id` | `memberId` claim | claim 为空时不写入 |
| `X-Platform-Member-Id` | `platformMemberId` claim | claim 为空时不写入 |

客户端传入的同名头会在过滤器最开始被 `headers.remove(...)` 全部删除，因此下游可以信任这些头。下游 `common-security` 的 `JwtAuthenticationFilter` 还会交叉校验 `X-User-Id` 与 token 中的用户 ID，不一致时返回 401。

### 3.5 401 / 403 输出格式

网关的 401（`AuthGlobalFilter.unauthorized`）：

- HTTP 状态码：`401 Unauthorized`
- `Content-Type: application/json`
- Body（统一 `Result` 结构，`data` 为 `null`）：

```json
{
  "code": 40100,
  "msg": "未登录或登录已过期",
  "data": null
}
```

网关**不会**输出 403。下游服务返回的 403 结构为：

```json
{
  "code": 40300,
  "msg": "无访问权限",
  "data": null
}
```

## 4. 路由表与新增服务路由

### 4.1 当前路由

| id | Path 断言 | 目标 | filters | 效果 |
| --- | --- | --- | --- | --- |
| `iam-service` | `/api/iam/**` | `lb://iam-service` | `StripPrefix=2` | `/api/iam/v1/auth/login` → `iam-service` 的 `/v1/auth/login` |

`StripPrefix=2` 去掉 `api`、`iam` 两段路径；服务端 Controller 路径为 `/v1/...`，不再感知网关前缀。

### 4.2 新增一个服务路由的标准步骤

以新增 `order-service` 为例：

1. **服务注册**：目标服务配置 `spring.application.name=order-service` 与相同的 Nacos `server-addr`，确保能在 Nacos 服务列表看到实例。
2. **新增路由**：在 `gateway/src/main/resources/application.yaml` 的 `spring.cloud.gateway.routes` 追加：

   ```yaml
   - id: order-service
     uri: lb://order-service
     predicates:
       - Path=/api/order/**
     filters:
       - StripPrefix=2
   ```

   `StripPrefix` 的值必须等于网关前缀的路径段数（`/api/order` 为 2 段）。
3. **白名单**：若存在无需登录的接口（登录、注册、回调等），在 `kemall.gateway.white-list` 精确追加路径；不要使用过宽的通配符。
4. **下游二次认证**：服务引入 `common-security`，Controller 路径不带 `/api/order` 前缀；需要权限点时使用 `@PreAuthorize`。
5. **文档聚合**：DISCOVER 模式会按 Nacos 服务自动发现文档，一般无需额外配置；如需排除，在 `knife4j.gateway.discover.excluded-services` 中追加服务名。
6. **验证**：先直连服务端口验证接口，再经 `http://<gateway>:8081/api/order/...` 验证路由与鉴权。

## 5. Nacos 注册与 discovery locator

- 注册中心地址：`spring.cloud.nacos.discovery.server-addr=${ke.addr:127.0.0.1}:8848`。
- 网关自身以服务名 `gateway` 注册到 Nacos，便于统一治理与文档聚合。
- `spring.cloud.gateway.discovery.locator.enabled=true` 会为**每个已注册服务**自动生成一条路由：
  - Path：`/{serviceId}/**`
  - 目标：`lb://{serviceId}`
  - 自动去掉路径首段服务名（locator 内部以路径重写实现，效果等同 `StripPrefix=1`）
- `lower-case-service-id: true` 保证自动路由使用小写服务名，避免 URL 大小写导致的匹配差异。

作用与副作用：

1. knife4j DISCOVER 依赖该 locator 生成 `/{serviceId}/v3/api-docs` 路由来抓取各服务文档。
2. 同一个服务会同时存在两种访问方式，例如 `/api/iam/**`（显式路由）与 `/iam-service/**`（locator 路由），两者都经过同一个 `AuthGlobalFilter`。
3. locator 会为所有注册服务（包括 `gateway` 自身）生成路由；`knife4j.gateway.discover.excluded-services` 只影响文档聚合列表，不会删除 locator 路由。
4. 服务名即 URL 前缀，属于对外暴露面，新增服务时应评估是否需要收紧白名单或关闭 locator（关闭后文档聚合失效）。

## 6. knife4j 文档聚合

开发期配置（`application.yaml`）：

```yaml
knife4j:
  gateway:
    enabled: true
    strategy: discover
    discover:
      enabled: true
      version: openapi3
      excluded-services:
        - gateway
```

- `strategy: discover` + `discover.enabled: true`：从 Nacos 发现服务，再通过 gateway locator 路由抓取各服务 `/{serviceId}/v3/api-docs` 进行聚合。
- 前置条件：`spring.cloud.gateway.discovery.locator.enabled=true`。
- 访问方式：
  - 聚合页面：`http://<gateway-host>:8081/doc.html`
  - 单个服务文档（经 locator）：`http://<gateway-host>:8081/iam-service/v3/api-docs`
  - 直连服务文档：`http://<iam-host>:8082/doc.html`
- 相关白名单已放行 `/doc.html`、`/webjars/**`、`/v3/api-docs/**`、`/**/v3/api-docs` 等路径。

生产包排除机制：

- 根 `pom.xml` 在 `pluginManagement` 中为 `spring-boot-maven-plugin` 的 `repackage` 执行配置了：

  ```xml
  <excludeGroupIds>com.github.xiaoymin,org.springdoc</excludeGroupIds>
  ```

- 效果：`package` 生成的可执行 fat jar 中不包含 knife4j / springdoc 依赖，文档能力不进入生产包；但依赖仍参与编译与 `spring-boot:run` 的开发类路径，因此开发期可正常使用。
- 生产环境应同时关闭相关配置（如 `knife4j.gateway.enabled=false`），避免无效配置与多余暴露。

## 7. 配置项总表

### 7.1 基础与服务发现

| 配置键 | 默认值 / 示例 | 作用 |
| --- | --- | --- |
| `server.port` | `8081` | 网关监听端口 |
| `spring.application.name` | `gateway` | Nacos 服务名 |
| `spring.profiles.default` | `dev` | 未指定 profile 时激活 dev |
| `spring.cloud.nacos.discovery.server-addr` | `${ke.addr:127.0.0.1}:8848` | Nacos 注册与发现地址 |
| `spring.cloud.gateway.discovery.locator.enabled` | `true` | 生成 `/{serviceId}/**` 自动路由 |
| `spring.cloud.gateway.discovery.locator.lower-case-service-id` | `true` | 自动路由使用小写服务名 |
| `ke.addr` | dev 为 `172.24.223.134` | 地址变量，按环境覆盖 |

### 7.2 路由

| 配置键 | 值 | 作用 |
| --- | --- | --- |
| `spring.cloud.gateway.routes[0].id` | `iam-service` | 路由 ID |
| `spring.cloud.gateway.routes[0].uri` | `lb://iam-service` | 目标服务（Nacos + LoadBalancer） |
| `spring.cloud.gateway.routes[0].predicates[0]` | `Path=/api/iam/**` | 路径断言 |
| `spring.cloud.gateway.routes[0].filters[0]` | `StripPrefix=2` | 去掉 `/api/iam` 两段前缀 |

### 7.3 Redis

| 配置键 | 默认值 | 作用 |
| --- | --- | --- |
| `spring.data.redis.host` | `${ke.addr:127.0.0.1}` | Redis 主机 |
| `spring.data.redis.port` | `6379` | Redis 端口 |
| `spring.data.redis.database` | `0` | Redis 库 |
| `spring.data.redis.timeout` | `5s` | 命令超时 |

### 7.4 鉴权（网关实际使用）

| 配置键 | 默认值 | 作用 |
| --- | --- | --- |
| `kemall.security.jwt.secret` | 无默认，按环境注入（Base64） | HMAC 验签密钥，必须与 IAM 一致 |
| `kemall.security.jwt.issuer` | `iam` | 要求 token 的 `iss` |
| `kemall.security.jwt.audience` | `kemall-api` | 要求 token 的 `aud` |
| `kemall.gateway.white-list` | 代码默认空列表 | 免鉴权 Ant 路径 |

> 注：`kemall.security.jwt.access-expiration` / `refresh-expiration` 属于签发方配置，网关不读取。

### 7.5 knife4j

| 配置键 | 值 | 作用 |
| --- | --- | --- |
| `knife4j.gateway.enabled` | `true` | 开启网关文档聚合 |
| `knife4j.gateway.strategy` | `discover` | 服务发现聚合模式 |
| `knife4j.gateway.discover.enabled` | `true` | 开启 DISCOVER |
| `knife4j.gateway.discover.version` | `openapi3` | 文档版本 |
| `knife4j.gateway.discover.excluded-services` | `gateway` | 聚合时排除网关自身 |

## 8. 排错表

| 状态码 | 最可能原因 | 排查方式 |
| --- | --- | --- |
| 401 | 未带 `Authorization`，或不是 `Bearer ` 前缀 | 检查请求头；`curl.exe -i -H "Authorization: Bearer <token>" http://127.0.0.1:8081/api/iam/...` |
| 401 | Token 过期、签名不匹配、`iss`/`aud` 不符、格式错误 | 查看网关日志 `[GATEWAY] JWT 验签失败`；解码 token 核对 `iss=iam`、`aud=kemall-api`、`exp` |
| 401 | `tokenPurpose` 不是 `ACCESS`（误用 refresh token） | 解码 token 检查 `tokenPurpose` 字段 |
| 401 | 会话不存在、已过期或 `revoked=true` | `redis-cli -h <host> -p 6379 GET iam:session:<sessionId>`；`TTL iam:session:<sessionId>` |
| 401 | Redis 不可达导致 fail-close | 查看日志 `[GATEWAY] 会话校验失败`；确认 `spring.data.redis.host/port` 与 Redis 状态 |
| 401 | 网关与 IAM 的 `kemall.security.jwt.secret` 不一致 | 对比两侧配置来源（按环境注入，勿输出明文） |
| 401 | 下游 `X-User-Id` 与 token 用户不一致 | 查看 iam-service 日志 `[SEC] 网关头与 token 用户不一致`；确认请求未伪造内部头 |
| 403 | 网关已放行，但下游无权限点 | 确认请求已过网关，查看 iam-service 日志与 `@PreAuthorize` 权限编码；检查 Redis 权限缓存 `iam:perm:{version}:...` |
| 404 | 路径未命中任何路由 | 路径必须以 `/api/iam/**` 或 `/{serviceId}/**` 开头；不要直接向网关请求 `/v1/...`；核对 `StripPrefix` 段数 |
| 404 | 文档地址写错 | 使用 `/doc.html`、`/iam-service/v3/api-docs`；确认对应服务已注册且 locator 已开启 |
| 503 | `lb://iam-service` 无可用实例 | 打开 Nacos 控制台确认 `iam-service` 实例在线；`curl.exe -i http://<iam-host>:8082/v3/api-docs` 验证服务本身 |
| 503 | Nacos 不可达 / 网关未成功注册发现 | 检查 `spring.cloud.nacos.discovery.server-addr` 与 Nacos 状态；查看网关启动日志中的 Nacos 连接信息 |
