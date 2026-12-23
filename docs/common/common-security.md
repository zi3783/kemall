# common-security 使用说明

`common-security` 负责**微服务的第二重 JWT 认证**与**方法级权限懒加载**，并提供请求级用户上下文 `UserContext`。网关完成第一道验签与会话撤销校验后，把请求转发到下游；下游用本模块再次验签，避免内网请求被伪造。

依赖边界：

- 依赖 `common-contract`（`JwtClaimsParser`、`Result`、`ErrorCodes`）与 `spring-boot-starter-web`、`spring-boot-starter-security`、`spring-boot-starter-data-redis`。
- 属于 Servlet 栈，**不能**用于 Spring Cloud Gateway（WebFlux）。网关只用 `common-contract` 的验签原语。
- 自动配置入口：`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 声明 `com.kemall.common.security.KemallSecurityAutoConfiguration`。模块已按"入口无关内核 + HTTP 入口 + RPC 入口"重组，代码分布于 `context` / `authority` / `consumer` / `token` / `install` / `http` / `rpc` / `method` 子包。

## 1. 双道校验整体链路

```mermaid
sequenceDiagram
    autonumber
    participant C as 客户端
    participant G as 网关
    participant S as 下游服务
    participant F as JwtAuthenticationFilter
    participant SC as SecurityFilterChain
    participant B as Controller/Service
    participant R as Redis

    C->>G: Authorization: Bearer <access token>
    G->>G: 第一道验签 + iss/aud + 会话撤销校验
    G->>S: 转发并注入 X-User-Id / X-Session-Id 等内部头
    S->>F: 进入 SecurityFilterChain 内的过滤器
    F->>F: 第二道验签（access 用途）
    F->>F: X-User-Id 与 token userId 交叉校验
    F->>F: 写 SecurityContextHolder（权限懒加载占位）与 UserContext
    F->>SC: 继续过滤链
    SC->>SC: 白名单 / OPTIONS / anyRequest().authenticated()
    SC->>B: 执行业务方法
    B->>SC: @PreAuthorize 求值时触发权限加载
    SC->>R: GET iam:perm:version + GET iam:perm:{version}:{cacheKey}
    R-->>SC: 权限编码 CSV（或空）
    B-->>C: Result JSON
```

关键点：

1. 网关是唯一做"会话是否被撤销"校验的地方，下游过滤器**不做**会话撤销。
2. 下游只做"token 是否可信 + 用户是否一致"，不做用户资料查询。
3. 权限不在过滤器阶段加载，只在 `@PreAuthorize` 求值时才访问 Redis，因此没有权限注解的接口 Redis 成本为 0。

## 2. 类与职责

| 类 | 包 | 职责 |
| --- | --- | --- |
| `KemallSecurityAutoConfiguration` | 根 `com.kemall.common.security` | 自动装配入口 |
| `MethodSecurityConfiguration` | `method` | `@EnableMethodSecurity` 开关 |
| `JwtSecurityProperties` | `token` | JWT 配置绑定 |
| `JwtTokenVerifier` | `token` | 验签门面，强制 access 用途 |
| `JwtClaimsParser` | `common-contract` | 纯验签原语（三方共用：IAM / 网关 / 本模块） |
| `SecurityContextInstaller` | `install` | 入口无关的上下文安装 / 卸载（HTTP 与 RPC 共用） |
| `LoginUser` / `UserContext` / `ShopScope` / `WorkspaceContexts` | `context` | 登录用户模型、ThreadLocal 上下文、店铺作用域 |
| `KemallAuthentication` | `context` | 已认证主体（credentials = rawToken） |
| `AuthorityLoader` / `RedisAuthorityLoader` / `NoopAuthorityLoader` / `LazyAuthoritySet` | `authority` | 权限加载 SPI 与懒加载权限集合 |
| `ConsumerSpaceLoader` / `RedisConsumerSpaceLoader` / `NoopConsumerSpaceLoader` | `consumer` | 消费者空间上下文加载 SPI 与默认实现（懒加载时调用，fail-close 返回 null） |
| `LazyConsumerSpace` | `consumer` | 消费者空间上下文懒加载持有器（首次访问才读 Redis，请求内只加载一次） |
| `JwtAuthenticationFilter` | `http` | HTTP 第二重认证过滤器 |
| `HttpSecurityProperties` | `http` | HTTP 安全开关与白名单 |
| `HttpSecurityConfiguration` | `http` | 默认 `SecurityFilterChain` |
| `KemallAuthenticationEntryPoint` / `KemallAccessDeniedHandler` | `http` | 401 / 403 输出 |
| `RpcSecurityProperties` | `rpc` | RPC 入口开关（前缀 `kemall.security.rpc`） |
| `KemallRpcHeaders` | `rpc` | Dubbo attachment key 约定 |
| `RpcSecurityBridge` | `rpc` | Dubbo SPI 过滤器 ↔ Spring bean 的静态桥 |
| `TokenPropagationFilter` | `rpc` | Consumer 侧透传 accessToken |
| `TokenAuthenticationFilter` | `rpc` | Provider 侧解析 token 重建安全上下文 |
| `RpcSecurityConfiguration` | `rpc` | 绑定 / 解绑桥（`@ConditionalOnClass(RpcContext)`） |

RPC 入口的完整说明见文末[第 17 节](#17-dubbo-rpc-入口安全rpc-子包)。

## 3. JwtSecurityProperties

前缀 `kemall.security.jwt`，由 `@EnableConfigurationProperties` 注册。

| 字段 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `secret` | `String` | 无 | Base64 编码 HMAC 密钥；按环境注入。缺失时 `JwtClaimsParser` 构造抛 `IllegalStateException` |
| `issuer` | `String` | `iam` | 签发者，验签时 `requireIssuer` 强校验 |
| `audience` | `String` | `kemall-api` | 受众，验签时 `requireAudience` 强校验 |
| `accessExpiration` | `long` | `1800` | Access Token 有效期（秒）。验签侧不读取，供签发方使用 |
| `refreshExpiration` | `long` | `604800` | Refresh Token 有效期（秒）。验签侧不读取，供签发方使用 |

对应 yaml：

```yaml
kemall:
  security:
    jwt:
      secret: ${KEMALL_JWT_SECRET}   # Base64，按环境注入；HS256 至少 32 字节
      issuer: iam
      audience: kemall-api
      access-expiration: 1800
      refresh-expiration: 604800
```

## 4. HttpSecurityProperties

前缀 `kemall.security`（HTTP 入口开关与白名单）。

| 字段 | 类型 | 默认值 | 对应配置键 | 作用 |
| --- | --- | --- | --- | --- |
| `filterEnabled` | `boolean` | `true` | `kemall.security.filter-enabled` | 是否装配 JWT 过滤器、默认过滤链、401/403 处理器 |
| `methodSecurityEnabled` | `boolean` | `true` | `kemall.security.method-security.enabled` | 是否启用 `@EnableMethodSecurity` |
| `whiteList` | `List<String>` | 空 `ArrayList` | `kemall.security.white-list` | 放行路径，Ant 风格 |

`methodSecurityEnabled` 字段本身未在代码中显式读取，真正的开关是 `MethodSecurityConfiguration` 上的 `@ConditionalOnProperty(prefix = "kemall.security", name = "method-security.enabled")`；两者绑定同一配置键。

## 5. JwtTokenVerifier

验签门面，底层委托 `JwtClaimsParser`。

```java
public JwtTokenVerifier(JwtClaimsParser parser);

public LoginUser verifyAccessToken(String token);
public JwtClaims parseAny(String token);
```

- `verifyAccessToken`：先 `parser.parse(token)`，再要求 `tokenPurpose == ACCESS`，否则抛 `BusinessException(ErrorCodes.UNAUTHORIZED)`；通过后把 claims 映射为 `LoginUser`。
- `parseAny`：只验签，不校验用途，供签发方 refresh 流程复用。
- 映射时只复制 `userId`、`sessionId`、`tenantId`、`shopId`、`memberId`、`platformMemberId`；`LoginUser.clientType` 不会被填充，恒为 `null`。

## 6. JwtAuthenticationFilter 逐步逻辑

继承 `OncePerRequestFilter`，构造参数为 `(JwtTokenVerifier, AuthorityLoader, ObjectMapper)`。

处理步骤：

1. 读取 `Authorization` 头。
2. 若头存在且以 `"Bearer "` 开头：
   1. 截取 `substring(7)` 作为 token；
   2. `jwtTokenVerifier.verifyAccessToken(token)` 验签并要求 `ACCESS` 用途；
   3. 读取 `X-User-Id` 头，若非空且与 token 中 userId 字符串不相等，打印 warn 并立即输出 401，**不继续过滤链**；
   4. 构造 `KemallAuthentication(user, new LazyAuthoritySet(authorityLoader, user))` 写入 `SecurityContextHolder`；
   5. 调用 `UserContext.set(user)` 写入请求级上下文。
3. 若 `Authorization` 缺失或不以 `Bearer ` 开头：不做任何认证，直接继续过滤链。
4. 若第 2 步任一环节抛 `BusinessException`、`JwtException` 或 `IllegalArgumentException`：打印 warn，输出 401，**不继续过滤链**。
5. 过滤链执行结束后，在 `finally` 中执行 `SecurityContextHolder.clearContext()` 与 `UserContext.clear()`，保证线程复用时不串用户。

行为要点：

- **无 token 不会在这里返回 401**：过滤器放行，由后续 `anyRequest().authenticated()` 与 `KemallAuthenticationEntryPoint` 返回 401。白名单路径则正常进入 Controller。
- 交叉校验只覆盖 `X-User-Id`；`X-Tenant-Id` 等头不参与校验，租户字段完全以 token claim 为准。
- 401 响应由过滤器直接写出，不经过 `GlobalExceptionHandler`：

```json
{"code":40100,"msg":"未登录或登录已过期","data":null}
```

- 过滤器不会调用 `authorityLoader`，权限加载被推迟到 `@PreAuthorize` 求值。
- 如果下游抛出异常，`finally` 仍会清理上下文。

## 7. KemallSecurityAutoConfiguration

自动配置类（`@AutoConfiguration`），`@EnableConfigurationProperties({JwtSecurityProperties, HttpSecurityProperties, RpcSecurityProperties})` 并 `@Import({MethodSecurityConfiguration, HttpSecurityConfiguration, RpcSecurityConfiguration})`。

### 7.1 Bean 清单与生效条件

| Bean 方法 | 返回类型 | 条件 | 说明 |
| --- | --- | --- | --- |
| `jwtClaimsParser` | `JwtClaimsParser` | `@ConditionalOnMissingBean` | 常驻，不受 `filter-enabled` 影响 |
| `jwtTokenVerifier` | `JwtTokenVerifier` | `@ConditionalOnMissingBean` | 常驻 |
| `redisAuthorityLoader` | `AuthorityLoader` | `@ConditionalOnClass(StringRedisTemplate.class)` + `@ConditionalOnMissingBean(AuthorityLoader.class)` | 默认 Redis 加载器 |
| `noopAuthorityLoader` | `AuthorityLoader` | `@ConditionalOnMissingBean(AuthorityLoader.class)` | 无 Redis 时的兜底，保证注入不失败 |
| `redisConsumerSpaceLoader` | `ConsumerSpaceLoader` | `@ConditionalOnClass(StringRedisTemplate.class)` + `@ConditionalOnMissingBean(ConsumerSpaceLoader.class)` | 默认 Redis 消费者空间加载器（注入 `ObjectMapper`） |
| `noopConsumerSpaceLoader` | `ConsumerSpaceLoader` | `@ConditionalOnMissingBean(ConsumerSpaceLoader.class)` | 无 Redis 时的兜底，恒返回无上下文 |
| `securityContextInstaller` | `SecurityContextInstaller` | `@ConditionalOnMissingBean` | 入口无关的上下文安装器（HTTP 与 RPC 共用），安装时组装懒加载句柄 |
| `jwtAuthenticationFilter` | `JwtAuthenticationFilter` | 位于 `HttpSecurityConfiguration` 内 | 第二重认证过滤器 |
| `jwtFilterRegistration` | `FilterRegistrationBean<JwtAuthenticationFilter>` | 同上 | `setEnabled(false)`，防止被 Servlet 容器重复注册 |
| `kemallAuthenticationEntryPoint` | `KemallAuthenticationEntryPoint` | 同上 | 401 输出 |
| `kemallAccessDeniedHandler` | `KemallAccessDeniedHandler` | 同上 | 403 输出 |
| `commonSecurityFilterChain` | `SecurityFilterChain` | 同上 + `@ConditionalOnMissingBean` | 默认过滤链；服务自定义自己的链后整体退让 |

`HttpSecurityConfiguration` 是独立 `@Configuration`，类级条件为：

```java
@ConditionalOnProperty(prefix = "kemall.security", name = "filter-enabled",
        havingValue = "true", matchIfMissing = true)
```

即默认开启，`kemall.security.filter-enabled: false` 时以下 Bean 全部不创建：过滤器、注册器、401/403 处理器、默认过滤链。注意 `JwtClaimsParser`、`JwtTokenVerifier`、`AuthorityLoader`、`ConsumerSpaceLoader`、`SecurityContextInstaller` 仍然创建（RPC 入口也依赖它们）。

`AuthorityLoader` 与 `ConsumerSpaceLoader` 的默认 Bean 都标了 `@ConditionalOnMissingBean`：应用里只要存在任意同类型 Bean（例如 IAM 的 `IamAuthorityLoader`），默认的 Redis/Noop 实现都会退让；若同时存在多个实现，用 `@Primary` 指定注入给过滤器的那一个。

### 7.2 默认过滤链细节

```java
http.csrf(csrf -> csrf.disable())
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .headers(h -> h.frameOptions(frame -> frame.sameOrigin()))
        .authorizeHttpRequests(auth -> {
            for (String path : properties.getWhiteList()) {
                auth.requestMatchers(path).permitAll();
            }
            auth.requestMatchers(HttpMethod.OPTIONS).permitAll()
                    .anyRequest().authenticated();
        })
        .exceptionHandling(e -> e
                .authenticationEntryPoint(entryPoint)
                .accessDeniedHandler(accessDeniedHandler))
        .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
```

| 配置 | 值 | 影响 |
| --- | --- | --- |
| CSRF | 关闭 | 无状态 API 不需要 CSRF token |
| Session | `STATELESS` | 不创建 HttpSession，不写 JSESSIONID |
| FrameOptions | `sameOrigin` | 允许同源 iframe（便于文档页） |
| 白名单 | 逐条 `requestMatchers(path).permitAll()` | 顺序按配置声明 |
| OPTIONS | 全部放行 | 预检请求不拦截 |
| 其他请求 | `authenticated()` | 未认证交给 EntryPoint |
| 异常处理 | EntryPoint + AccessDeniedHandler | 401/403 均为 `Result` JSON |
| 过滤器位置 | `UsernamePasswordAuthenticationFilter` 之前 | 先于表单登录过滤器 |

未配置 `cors()`；跨域请在网关或服务自身处理。安全检查表：默认链不覆盖 CORS、不允许匿名访问非白名单路径；如使用 actuator、上传等端点，需显式加入白名单。

## 8. MethodSecurityConfiguration

```java
@Configuration
@EnableMethodSecurity
@ConditionalOnProperty(prefix = "kemall.security", name = "method-security.enabled",
        havingValue = "true", matchIfMissing = true)
public class MethodSecurityConfiguration {}
```

- 默认开启方法级安全，`@PreAuthorize`、`@PostAuthorize` 等注解生效。
- 关闭后 `@PreAuthorize` 不再求值，也不会触发权限加载。
- 该配置独立于 `filter-enabled`：可以关闭默认过滤链但仍保留方法级鉴权（需自行建立认证）。

## 9. KemallAuthentication 与 LazyAuthoritySet

### 9.1 KemallAuthentication

继承 `AbstractAuthenticationToken`：

| 成员 | 行为 |
| --- | --- |
| 构造 `KemallAuthentication(LoginUser, LazyAuthoritySet, String rawToken)` | 标记已认证；`rawToken` 作为 credentials 保存，供下游 RPC 透传 |
| `getPrincipal()` | 返回 `LoginUser` |
| `getCredentials()` | 返回构造时传入的原始 accessToken；无凭据来源时为 `null` |
| `getLoginUser()` | 返回 `LoginUser` |
| `getAuthorities()` | 返回 `LazyAuthoritySet`（首次遍历才触发 Redis 加载） |

因为构造时即标记已认证，`anyRequest().authenticated()` 在过滤器写入认证后直接放行。

### 9.2 LazyAuthoritySet

继承 `AbstractSet<GrantedAuthority>`，是 `KemallAuthentication` 的 authorities。

- `iterator()` 与 `size()` 都会先调用 `ensureLoaded()`。
- 首次加载触发 `authorityLoader.loadAuthorities(user)`，把权限编码包装为 `SimpleGrantedAuthority` 放入 `LinkedHashSet`。
- 加载结果与 `loaded` 标志用 `volatile` + `ReentrantLock` 双重检查，同一请求内只加载一次。使用锁而非 `synchronized`：加载会阻塞 Redis I/O，JDK 21 的 `synchronized` 会钉住虚拟线程载体线程，`ReentrantLock` 不会。
- 加载抛异常时打印 warn 并降级为空集合（fail-close），不中断请求。
- 空编码、null 编码会被过滤。

"无权限接口 0 Redis 成本"的原因：过滤器设置认证时只创建 `LazyAuthoritySet` 对象，不触发加载；只有 Spring Security 在求值 `hasAuthority(...)` 时才会遍历 authorities，从而调用 `iterator()`。没有 `@PreAuthorize` 的方法不会访问权限集合。

## 10. AuthorityLoader 三兄弟

### 10.1 AuthorityLoader

```java
public interface AuthorityLoader {
    Set<String> loadAuthorities(LoginUser user);
}
```

契约要求：加载失败应返回空集（fail-close），不得抛异常中断请求。

### 10.2 NoopAuthorityLoader

`loadAuthorities` 恒返回 `Set.of()`。仅在 classpath 无 Redis 且没有其他实现时作为兜底，保证过滤器注入不失败。此时所有 `@PreAuthorize` 都会因空权限而 403。

### 10.3 RedisAuthorityLoader

默认实现，只读 Redis，不回源 DB。

处理流程：

1. `user == null` 或 `sessionId` 为空 → `Set.of()`；
2. 用 `PermissionCacheKeyBuilder.cacheKey(sessionId, tenantId, shopId, memberId, platformMemberId)` 生成逻辑 key；
3. `GET iam:perm:version`，取不到则用 `PermissionCacheKeys.DEFAULT_VERSION`（`"0"`）；
4. `GET iam:perm:{version}:{cacheKey}`；
5. miss（null）→ `Set.of()`；
6. 值为 `"-"` 或空白 → `Set.of()`（表示明确无权限）；
7. 否则按英文逗号切分，过滤空白，收集为 `LinkedHashSet`；
8. 任意异常 → warn 日志 + `Set.of()`（fail-close）。

成本：带 `@PreAuthorize` 的请求最多 2 次 Redis GET（版本 + 条目），同一请求内只执行一次。

缓存 key 的 workspace 推导（详见 [common-contract](./common-contract.md)）：

- 有 `platformMemberId` → `PLATFORM`；
- 否则有 `shopId > 0` → `SHOP`；
- 否则有 `tenantId` → `TENANT`；
- 否则 `NONE`。

## 11. LoginUser 与 UserContext

### 11.1 LoginUser

`@Data @Builder`，实现 `Serializable`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `userId` | `Long` | 登录用户 ID（token `sub`） |
| `sessionId` | `String` | 会话 ID，权限缓存 key 的组成部分 |
| `tenantId` | `Long` | 租户 ID |
| `shopId` | `Long` | 店铺 ID |
| `memberId` | `Long` | 租户成员 ID |
| `platformMemberId` | `Long` | 平台成员 ID |
| `clientType` | `String` | 登录客户端类型，签发方可选写入；`JwtTokenVerifier` 不会填充 |

工作空间判定：

| 方法 | 条件 |
| --- | --- |
| `inTenantWorkspace()` | `tenantId != null && shopId == null && memberId != null` |
| `inShopWorkspace()` | `tenantId != null && shopId != null && memberId != null` |
| `inPlatformWorkspace()` | `platformMemberId != null` |

### 11.2 UserContext

基于 `ThreadLocal<LoginUser>` 的请求级上下文（另持有一个消费者空间懒加载句柄）：

| 方法 | 行为 |
| --- | --- |
| `set(LoginUser user, LazyConsumerSpace consumerSpace)` | 写入当前线程的登录用户与消费者空间懒加载句柄（仅 `SecurityContextInstaller` 调用） |
| `Optional<LoginUser> current()` | 不存在时返回 `Optional.empty()` |
| `LoginUser required()` | 不存在时抛 `IllegalStateException("当前请求未认证")` |
| `Long currentUserId()` | 无上下文返回 `null` |
| `Long currentTenantId()` | 无上下文返回 `null` |
| `Optional<ConsumerSpaceContext> consumerSpace()` | 消费者空间上下文；首次调用触发 Redis 加载，无上下文/会话失效返回 `empty` |
| `ConsumerSpaceContext requiredConsumerSpace()` | 必须存在消费者空间的场景使用；缺失抛 `CONSUMER_SPACE_REQUIRED`(40003) |
| `clear()` | 移除当前线程的登录用户与消费者空间句柄 |

使用建议：

```java
// 可选场景用 current()
UserContext.current().ifPresent(u -> log.info("userId={}", u.getUserId()));

// 必须登录的场景用 required()，但白名单接口不要调用
Long tenantId = UserContext.required().getTenantId();
```

### 11.3 消费者空间上下文懒加载

消费者（C 端）的"当前租户/店铺空间"是独立于管理员工作空间的第二套协议：不进入 JWT claims，仅存 Redis（`iam:consumer:space:{sessionId}`，契约见 [common-contract](./common-contract.md) 的 `ConsumerSpaceContext`）。下游服务通过以下方式读取：

```java
ConsumerSpaceContext space = UserContext.requiredConsumerSpace();      // 必须有时
UserContext.consumerSpace().ifPresent(s -> log.info("shopId={}", s.getShopId()));
```

**懒加载语义**（对比 `LazyAuthoritySet`）：

| 阶段 | 行为 |
| --- | --- |
| 安装（`SecurityContextInstaller.install`） | 只创建 `LazyConsumerSpace` 对象，**不访问 Redis** |
| 首次访问 `consumerSpace()` / `requiredConsumerSpace()` | 触发 `ConsumerSpaceLoader.load(user)` 加载，结果缓存到请求结束 |
| 同一请求再次访问 | 直接返回缓存，不再访问 Redis |
| 加载异常 | warn 日志 + 降级为无上下文（fail-close），不中断请求 |

**加载顺序**（`RedisConsumerSpaceLoader`）：

1. `user` 或 `sessionId` 为空 → 返回 `null`；
2. `GET iam:session:{sessionId}`：key 不存在或 `revoked=true` → 返回 `null`（**会话失效即上下文不可用**，会话过期由 key TTL 保证）；
3. `GET iam:consumer:space:{sessionId}`：不存在 → 返回 `null`；
4. 反序列化为 `ConsumerSpaceContext`；`context.userId` 与登录用户不一致 → 返回 `null`（防串号）；
5. 任意异常 → warn + `null`。

**成本**：不使用该上下文的接口 0 次 Redis 调用；首次访问 2 次 GET；同请求内复用不再访问。

**覆盖方式**：自定义 `ConsumerSpaceLoader` Bean（例如改读本地缓存或其它存储），默认 Redis/Noop 实现自动退让。

**注意**：

- `LazyConsumerSpace` 绑定的是安装时刻的 `LoginUser`；同一请求内 IAM 自身切换空间（`/v1/customer/space/switch`）不会刷新已加载的缓存，业务需以接口返回值为准。
- 异步线程 / 线程池中 `UserContext` 为空，`consumerSpace()` 返回 `empty`；需要显式传递 `ConsumerSpaceContext`。
- 上下文存在不等于业务合法：下单等写操作仍应在 SQL 层带 `tenant_id + shop_id` 条件兜底。

## 12. KemallAuthenticationEntryPoint 与 KemallAccessDeniedHandler

| 类 | 触发时机 | HTTP | 响应体 |
| --- | --- | --- | --- |
| `KemallAuthenticationEntryPoint` | 未认证访问受保护资源 | 401 | `Result.fail(ErrorCodes.UNAUTHORIZED)`，即 code 40100 |
| `KemallAccessDeniedHandler` | 已认证但过滤链层面拒绝 | 403 | `Result.fail(ErrorCodes.FORBIDDEN)`，即 code 40300 |

两者都设置 `application/json` 与 UTF-8，直接写响应流。

注意：`@PreAuthorize` 失败抛出的 `AccessDeniedException` 发生在 Controller 方法调用阶段，若服务引入了 `common-web`，会被其 `GlobalExceptionHandler` 捕获并返回 403 `Result`；过滤链层面的拒绝才走 `KemallAccessDeniedHandler`。两者响应体一致。

## 13. 新服务接入方式

### 13.1 依赖

```xml
<dependency>
    <groupId>com.kemall</groupId>
    <artifactId>common-security</artifactId>
    <version>${project.version}</version>
</dependency>
```

无需额外 `@Import`，自动配置已注册。

### 13.2 配置

```yaml
spring:
  data:
    redis:
      host: ${KE_REDIS_HOST:127.0.0.1}
      port: 6379
      database: 0

kemall:
  security:
    filter-enabled: true
    method-security:
      enabled: true
    white-list:
      - /v1/auth/login
      - /v1/public/**
      - /doc.html
      - /webjars/**
      - /v3/api-docs
      - /v3/api-docs/**
      - /swagger-ui/**
      - /favicon.ico
      - /error
    jwt:
      secret: ${KEMALL_JWT_SECRET}   # 按环境注入，务必与网关/IAM 一致
      issuer: iam
      audience: kemall-api
```

### 13.3 使用

```java
@GetMapping("/v1/orders")
@PreAuthorize("hasAuthority('order:order:list')")
public Result<PageResult<OrderDto>> list(PageQuery query) {
    Long userId = UserContext.currentUserId();
    ...
}
```

接入自检：

1. 无 token 访问受保护接口 → 401，body 为 `Result`。
2. 携带 refresh token 访问 → 401（用途不符）。
3. 伪造 `X-User-Id` 与 token 不一致 → 401。
4. 白名单接口无 token 可访问。
5. 有 `@PreAuthorize` 的接口在 Redis 有权限时 200，无权限时 403。
6. 同一请求内只出现一次权限加载日志（可用 debug 观察）。

## 14. 自定义 AuthorityLoader

默认 `RedisAuthorityLoader` 只读不回源。签发方（IAM）需要 miss 回源并回填，可用 `@Primary` 覆盖：

```java
@Component
@Primary
public class IamAuthorityLoader implements AuthorityLoader {

    private final PermissionAppService permissionAppService;

    public IamAuthorityLoader(PermissionAppService permissionAppService) {
        this.permissionAppService = permissionAppService;
    }

    @Override
    public Set<String> loadAuthorities(LoginUser user) {
        if (user == null || user.getSessionId() == null || user.getSessionId().isBlank()) {
            return Set.of();
        }
        PermissionScope scope = PermissionScopeFactory.resolve(
                user.getTenantId(), user.getShopId(),
                user.getMemberId(), user.getPlatformMemberId());
        return permissionAppService.loadAuthorities(user.getSessionId(), scope);
    }
}
```

注意：由于自动配置的默认 `AuthorityLoader` 带 `@ConditionalOnMissingBean`，只要应用中存在任意实现，默认实现就不会创建；`@Primary` 用于存在多个实现时明确注入目标。自定义实现必须遵守 fail-close：异常时返回空集，不要抛出中断请求。

## 15. 生产注意事项

1. **密钥**：`kemall.security.jwt.secret` 只通过环境变量/配置中心注入，禁止提交到仓库；所有服务与网关必须一致，Base64 解码后满足 HS256 32 字节下限。轮换会使全部存量 token 立即失效。
2. **时钟**：`JwtClaimsParser` 未配置允许的时钟偏移（clock skew），各服务需保证 NTP 同步，否则临界过期 token 可能表现不一致。
3. **会话撤销**：权限加载不做撤销校验，撤销能力主要依赖网关；但消费者空间上下文加载会校验 `iam:session:{sessionId}` 存在且未撤销（fail-close），因为上下文与会话绑定。若存在绕过网关的内网直连，需额外防护。
4. **fail-close 可观测**：Redis 不可用或 key 缺失时权限为空，表现为 403。请对连续 403、`[SEC] 从 Redis 加载权限失败` 日志建立告警，避免把权限故障误判为业务拒绝。
5. **权限版本**：`iam:perm:version` 递增后旧条目不会再被读取，但不会自动删除，需签发方设置 TTL 或定期清理。
6. **上下文清理**：`finally` 已清理 `SecurityContextHolder` 与 `UserContext`；使用线程池或 `CompletableFuture` 时上下文不会传播，需要显式传 `LoginUser`。
7. **虚拟线程**：`spring.threads.virtual.enabled=true` 下 ThreadLocal 仍按线程隔离，行为不变；但异步切换线程后上下文会丢失。
8. **自定义过滤链**：服务若定义自己的 `SecurityFilterChain`，默认链退让。此时要么手动 `addFilterBefore` 加入 `JwtAuthenticationFilter`，要么设置 `kemall.security.filter-enabled: false` 并完全自建认证。
9. **日志**：过滤器只记录 warn 级别失败信息，不打印 token 内容；自定义 `AuthorityLoader` 也不要记录权限码明细与 token。
10. **脱敏**：原 `DesensitizeUtils` 已从本模块移除；需要脱敏时请在业务服务内自行实现，或另建公共工具模块。

## 16. 排错表

| 现象 | 可能原因 | 处理 |
| --- | --- | --- |
| 启动失败，日志含 `jwt secret 未配置` | 未配置 `kemall.security.jwt.secret` | 通过环境变量注入合法 Base64 密钥 |
| 所有带 token 请求都 401 | 密钥/issuer/audience 与签发方不一致；token 过期；用了 refresh token | 核对三方配置；确认 `tokenPurpose=ACCESS`；重新登录 |
| 无 token 访问白名单接口正常，访问其他接口 401 | 预期行为 | 非白名单路径需要 access token |
| 网关能通过，下游仍 401 | 下游密钥不同；`X-User-Id` 与 token 不一致 | 统一密钥；检查网关是否注入了错误的用户头 |
| 合法 token 访问 `@PreAuthorize` 接口 403 | Redis key 缺失、版本号不匹配、权限未分配；Redis 不可用触发 fail-close | 检查 `iam:perm:version` 与 `iam:perm:{version}:{cacheKey}`；查看失败日志 |
| 未标注 `@PreAuthorize` 的接口也 403 | 方法级安全关闭后仍被其他规则拦截，或自定义链配置了额外授权 | 检查服务自定义 `SecurityFilterChain` |
| `@PreAuthorize` 完全不生效 | `kemall.security.method-security.enabled=false`；同类内部自调用；代理未生效 | 开启开关；通过代理调用；确认方法是 `public` |
| `UserContext.required()` 抛 `IllegalStateException` | 白名单路径或未带 token；异步线程 | 改用 `current()`；显式传递 `LoginUser` |
| 服务自定义链后 `UserContext` 永远为空 | 默认链退让，过滤器未加入自定义链 | 手动加入 `JwtAuthenticationFilter` 或关闭 `filter-enabled` 自建 |
| `AuthorityLoader` 注入报多个 Bean | 应用中存在多个实现且无 `@Primary` | 给目标实现加 `@Primary` |
| 401 响应不是 `Result` JSON | 请求被其他安全链或容器错误页处理 | 确认默认链生效；检查是否有其他 `SecurityFilterChain` / `ErrorController` 覆盖 |
| 权限每次请求都查 Redis | 预期每请求最多 2 次 GET；若同一请求内多次查询，说明未走 `LazyAuthoritySet` | 检查是否自行构造了 `KemallAuthentication` 或直接调用 `AuthorityLoader` |
| `requiredConsumerSpace()` 抛 40003 | 消费者未调用 `/v1/customer/space/switch`；或已 `leave`；或会话被撤销/过期 | 前端先切换空间；检查 `iam:consumer:space:{sessionId}` 与 `iam:session:{sessionId}` |
| 已切换空间但下游取不到上下文 | 下游与 IAM 的 Redis 库不一致；`sessionId` 不一致（如跨会话调用）；上下文已过期 | 核对两侧 `spring.data.redis.database`；确认同一 sessionId；查看 `TTL iam:consumer:space:{sessionId}` |
| 消费者空间上下文解析后为 null 且日志有 `与登录用户不匹配` | Redis 中的 `userId` 与当前 token 用户不同（串号或脏数据） | 清理该 sessionId 的上下文 key 后重新切换 |

## 工作空间作用域：WorkspaceContexts / ShopScope

位置：`com.kemall.common.security.context.WorkspaceContexts`、`com.kemall.common.security.context.ShopScope`。

多租户 SaaS 下，大量接口都要求「必须处于某店铺空间」。此前各业务子域各自复制一段 `tenantId/shopId` 判空逻辑，容易漂移；现在统一由本类解析。

| 方法 | 返回 | 说明 |
| --- | --- | --- |
| `currentShop()` | `Optional<ShopScope>` | 仅当 `tenantId>0 && shopId>0` 时有值；未登录或非店铺空间返回 empty |
| `requireShop()` | `ShopScope` | 缺失时抛公共 `SHOP_REQUIRED`(40002) |
| `currentTenant()` | `Optional<Long>` | 租户 ID（>0 才返回），适用于租户级管理接口 |
| `isPlatformWorkspace()` | `boolean` | 无租户且无店铺，视为平台空间 |

`ShopScope` 是 `record ShopScope(long tenantId, long shopId)`，可直接作为 Service 方法参数传递，避免在业务代码里散落两个 long。

推荐用法（保留业务错误码）：

```java
public static ShopScope requireShop() {
    return WorkspaceContexts.currentShop()
            .map(scope -> new ShopScope(scope.tenantId(), scope.shopId()))
            .orElseThrow(() -> new SpuBusinessException(SpuErrorCode.SPU_SCOPE_REQUIRED));
}
```

注意：

- 本类**不做权限判断**，店铺归属/越权仍需在 SQL 层带 `tenant_id + shop_id` 条件兜底。
- 平台管理接口不要用 `requireShop()`，应使用 `isPlatformWorkspace()` 或 `currentTenant()`。
- 异步线程中 `UserContext` 为空，`currentShop()` 会返回 empty；需要显式传递 `ShopScope`。

## 17. Dubbo RPC 入口安全（rpc 子包）

### 17.1 设计动机

HTTP 入口用 `JwtAuthenticationFilter` 从 `Authorization` 头重建上下文；Dubbo 调用没有 `HttpServletRequest`，需要独立入口。但两者**唯一差异是"从哪里取凭据"**：取到 `LoginUser` + 原始 token 后，都交给入口无关的 `SecurityContextInstaller` 安装。因此模块拆成：

- `context` / `authority` / `token` / `install`：入口无关内核；
- `http`：HTTP 入口；
- `rpc`：Dubbo 入口（`@ConditionalOnClass(RpcContext.class)` 懒加载，无 Dubbo 依赖的服务不受影响）。

### 17.2 调用链路

```mermaid
sequenceDiagram
    autonumber
    participant CU as Consumer（如 cart-service）
    participant CP as TokenPropagationFilter
    participant PR as Provider（如 product-service）
    participant PA as TokenAuthenticationFilter
    participant V as JwtTokenVerifier
    participant I as SecurityContextInstaller
    participant M as Provider 方法体

    CU->>CP: 发起 Dubbo 调用（SecurityContext 含 KemallAuthentication.credentials=rawToken）
    CP->>CP: attachment[kemall-access-token] = rawToken（仅当 credentials 为 token）
    CP->>PR: 传输（finally 移除 attachment，防线程复用残留）
    PR->>PA: 进入 Provider 过滤链
    alt attachment 无 token
        PA->>M: 直接放行（内部调用合法路径）
    else 有 token 且验签通过
        PA->>V: verifyAccessToken(token) 强制 ACCESS 用途
        V-->>PA: LoginUser
        PA->>I: install(user, token)
        PA->>M: 执行业务方法（UserContext 可用）
        PA->>I: finally clear()
    else 有 token 但验签失败
        PA-->>PR: 抛 RpcException（快速失败，不降级匿名）
    end
```

### 17.3 组件

| 类 | 侧 | 职责 |
| --- | --- | --- |
| `TokenPropagationFilter` | Consumer（`@Activate(group=CONSUMER)`） | 从 `KemallAuthentication.getCredentials()` 取 rawToken 写入 `RpcContext.getClientAttachment()`，`finally` 移除 |
| `TokenAuthenticationFilter` | Provider（`@Activate(group=PROVIDER)`） | 从 `RpcContext.getServerAttachment()` 取 token → 验签 → `install`，`finally` `clear()` |
| `KemallRpcHeaders` | 约定 | attachment key：`kemall-access-token` |
| `RpcSecurityBridge` | 桥 | Dubbo Filter 由 SPI 实例化、不归 Spring 管，用静态桥持有 `JwtTokenVerifier` 与 `SecurityContextInstaller` |
| `RpcSecurityConfiguration` | 装配 | 容器启动时 `bind`、关闭时 `unbind`；`@ConditionalOnClass(RpcContext)` + `kemall.security.rpc.enabled`（默认 true） |
| `RpcSecurityProperties` | 配置 | 前缀 `kemall.security.rpc`，开关 `enabled` |
| `KemallRpcExceptionFilter` | Provider（`@Activate(group=PROVIDER, order=-10000)`，Filter 链最外层） | 异常出口统一转换：`RpcException` 透传；`AccessDeniedException` → `"40300:message"`；`BusinessException` → `"code:message"`；其他 Exception → `"50000:..."`（记 `[SEC]` 错误日志） |

SPI 注册文件 `META-INF/dubbo/org.apache.dubbo.rpc.Filter`：

```properties
kemallTokenPropagation=com.kemall.common.security.rpc.TokenPropagationFilter
kemallTokenAuthentication=com.kemall.common.security.rpc.TokenAuthenticationFilter
kemallRpcException=com.kemall.common.security.rpc.KemallRpcExceptionFilter
```

### 17.4 语义约定

- **无 token → 放行**：定时任务、系统内部调用的合法路径；鉴权由方法级 `@PreAuthorize` / `UserContext.required()` 兜底。
- **坏 token → 快速失败**：过期 / 签名错误 / 用途不符时抛 `RpcException`，**不静默降级为匿名**。
- **前提**：Dubbo 端口仅内网可达（不经网关）。若网络未隔离，应关闭无 token 放行并收紧为强制校验（自行改造 `TokenAuthenticationFilter`）。
- Filter **只抛 `RpcException`**，不抛业务异常。

### 17.5 配置

```yaml
kemall:
  security:
    rpc:
      enabled: true            # 默认 true；classpath 无 Dubbo 时自动跳过

dubbo:
  provider:
    filter: -authenticationResolver,-authenticationExceptionTranslator
  consumer:
    filter: -authenticationPrepare,-contextHolderParametersSelectedTransfer
```

### 17.6 必须禁用 Dubbo 内置的 spring-security filter

Dubbo 3.3.x 核心 jar 内置了 `dubbo-spring-security` 模块，classpath 存在 Spring Security + Jackson 时会 `@Activate(onClass=...)` 自动启用 4 个 filter：

| 侧 | SPI 名 | 作用 |
| --- | --- | --- |
| Consumer | `authenticationPrepare` | 把整个 `SecurityContext` 序列化进 attachment |
| Consumer | `contextHolderParametersSelectedTransfer` | 传递 SecurityContext 参数 |
| Provider | `authenticationResolver` | 从 attachment 反序列化 `SecurityContext` |
| Provider | `authenticationExceptionTranslator` | 认证异常转换 |

问题：Provider 反序列化时，`KemallAuthentication` 不在 Spring Security 的 Jackson allowlist 中，直接抛：

```
java.lang.IllegalArgumentException: The class with com.kemall.common.security.context.KemallAuthentication
and name of ... is not in the allowlist ...
```

本模块的设计是**只透传 rawToken 字符串**、Provider 重新验签重建上下文（`LazyAuthoritySet` 也无法随 SecurityContext 一起序列化），因此必须用 `-` 前缀把上述 4 个内置 filter 从默认链中剔除。**不要**去给 `KemallAuthentication` 加 Jackson Mixin / allowlist。

### 17.7 接入自检

1. Consumer 有登录态发起 RPC：Provider 方法体内 `UserContext.currentUserId()` 应等于 Consumer 侧用户 ID。
2. 无 token 的内部调用：Provider 正常执行、不报错。
3. 篡改 / 过期 token：Consumer 收到 `RpcException`（Provider 侧日志 `[SEC] RPC token 认证失败`）。
4. Provider 方法执行完毕后 `finally` 已 `clear()`，后续复用线程不串号。
5. 若启动日志出现 `The class ... is not in the allowlist`，说明 17.5 的 filter 排除未生效。

