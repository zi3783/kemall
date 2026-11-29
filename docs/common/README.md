# common 公共模块总览与复用指南

`common` 是 kemall 各微服务共享的能力集合，只承载"跨服务一致"的横切逻辑：统一响应、错误码、JWT 契约、第二重认证、权限懒加载、全局异常、Jackson、OpenAPI、MyBatis-Plus 基类与拦截器。

技术基线（以根 `pom.xml` 为准）：

| 项 | 值 |
| --- | --- |
| Spring Boot | 3.2.11（`spring-boot-starter-parent`） |
| Java | 21（根 pom `maven.compiler.source/target=21`） |
| jjwt | 0.12.6 |
| MyBatis-Plus | 3.5.15 |
| knife4j | 4.5.0（`knife4j-openapi3-jakarta-spring-boot-starter`） |
| Servlet 栈 | Servlet API（jakarta），网关为 WebFlux 不适用 `common-security` |

## 1. 子模块定位

| 模块 | 定位 | 关键依赖（传递） | 是否可单独用于 WebFlux |
| --- | --- | --- | --- |
| `common-contract` | 纯 Java 契约：`Result`/`PageResult`/`PageQuery`、错误码、`BusinessException`、请求头与 claim 常量、权限缓存 key、JWT 验签原语 `JwtClaimsParser` | 仅 `jjwt-api`（impl/jackson 为 runtime） | 可以 |
| `common-security` | 第二重 JWT 认证过滤器、`LoginUser`/`UserContext`、懒加载权限、默认 `SecurityFilterChain` 与方法级安全 | `common-contract`、`spring-boot-starter-web`、`spring-boot-starter-security`、`spring-boot-starter-data-redis`、`spring-boot-autoconfigure`、jjwt | 不可以（Servlet 栈） |
| `common-web` | Web 横切：全局异常处理、Jackson 时间格式、OpenAPI(knife4j) 基础配置 | `common-contract`、`spring-boot-starter-web`、`spring-boot-starter-validation`、`spring-security-core`、`knife4j-openapi3-jakarta-spring-boot-starter` | 不可以 |
| `common-data` | 数据层：MyBatis-Plus 分页/租户拦截器、`BasePO`、`createdAt/updatedAt` 自动填充 | `common-contract`、`common-security`、`mybatis-plus-spring-boot3-starter`、`mybatis-plus-extension`、`mybatis-plus-jsqlparser` | 不可以 |

详细契约见：

- [common-contract](./common-contract.md)
- [common-security](./common-security.md)
- [common-web](./common-web.md)
- [common-data](./common-data.md)

## 2. 依赖关系与构建顺序

```mermaid
graph LR
    contract["common-contract<br/>纯契约 + jjwt"]
    web["common-web<br/>异常/Jackson/OpenAPI"]
    security["common-security<br/>JWT 第二道 + 权限懒加载"]
    data["common-data<br/>MyBatis-Plus"]

    contract --> web
    contract --> security
    contract --> data
    security --> data
```

说明：

- `common-web` 与 `common-security` 互不依赖，可分别引入。
- `common-data` 同时依赖 `common-contract` 和 `common-security`（租户拦截器需要读取 `UserContext`）。
- `gateway` 只依赖 `common-contract`，因为 `common-security` 会引入 `spring-boot-starter-web`（Servlet），与 WebFlux 冲突。

Maven reactor 会按依赖自动排序，实际构建顺序为：`common-contract` → `common-web` / `common-security`（并行）→ `common-data` → 各业务服务。

在仓库根目录构建并安装到本地仓库：

```bash
mvn -pl common/common-contract,common/common-security,common/common-web,common/common-data -am clean install -DskipTests
```

> 只构建 common 时带上 `-am`，避免上游依赖缺失；直接 `mvn clean install` 会构建全部模块。

## 3. 新微服务接入 checklist

### 3.1 加依赖

按需引入，`iam-server` 的完整组合可作为模板：

```xml
<!-- 统一响应、错误码、JWT 契约：所有服务都建议显式引入（api 模块只需要它） -->
<dependency>
    <groupId>com.kemall</groupId>
    <artifactId>common-contract</artifactId>
    <version>${project.version}</version>
</dependency>

<!-- Web 横切：异常处理、Jackson、OpenAPI -->
<dependency>
    <groupId>com.kemall</groupId>
    <artifactId>common-web</artifactId>
    <version>${project.version}</version>
</dependency>

<!-- 第二重 JWT 认证、UserContext、@PreAuthorize 权限懒加载 -->
<dependency>
    <groupId>com.kemall</groupId>
    <artifactId>common-security</artifactId>
    <version>${project.version}</version>
</dependency>

<!-- 数据层基类、分页、可选租户拦截 -->
<dependency>
    <groupId>com.kemall</groupId>
    <artifactId>common-data</artifactId>
    <version>${project.version}</version>
</dependency>
```

引入后无需写 `@Import`、无需 `@ComponentScan` 额外配置，三个模块均通过 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 自动装配：

| 模块 | 注册的自动配置类 |
| --- | --- |
| `common-security` | `com.kemall.common.security.config.CommonSecurityAutoConfiguration`（同时 `@Import(CommonMethodSecurityConfiguration.class)`） |
| `common-web` | `com.kemall.common.web.config.CommonWebAutoConfiguration`、`JacksonAutoConfiguration`、`OpenApiAutoConfiguration` |
| `common-data` | `com.kemall.common.data.config.CommonDataAutoConfiguration` |

### 3.2 配 yaml

最小可用配置（JWT 密钥必须按环境注入，禁止写入仓库）：

```yaml
spring:
  application:
    name: order-service          # OpenAPI 标题缺省取该值
  data:
    redis:                       # RedisAuthorityLoader 依赖 StringRedisTemplate
      host: ${KE_REDIS_HOST:127.0.0.1}
      port: 6379
      database: 0

kemall:
  security:
    white-list:                  # 服务本地路径，不含网关前缀
      - /v1/public/**
      - /doc.html
      - /webjars/**
      - /v3/api-docs
      - /v3/api-docs/**
      - /swagger-ui/**
      - /error
    jwt:
      secret: ${KEMALL_JWT_SECRET}   # Base64，HS256 至少 32 字节，按环境注入
      issuer: iam
      audience: kemall-api
      access-expiration: 1800
      refresh-expiration: 604800
```

- 白名单路径是服务自身路径。网关已用 `StripPrefix` 去掉 `/api/{service}` 前缀，因此不要写网关前缀。
- `kemall.security.jwt.secret` 缺失时，`JwtClaimsParser` 构造会抛 `IllegalStateException("jwt secret 未配置")`，应用启动失败。
- 若服务不需要认证（纯内部服务），可设 `kemall.security.filter-enabled: false`，此时不会创建默认过滤链与 JWT 过滤器，但 `JwtClaimsParser`/`JwtTokenVerifier`/`AuthorityLoader` 仍然存在。

### 3.3 使用能力

```java
// 统一返回
return Result.success(dto);

// 业务异常
throw new BusinessException(ErrorCodes.NOT_FOUND);

// 取当前用户
Long userId = UserContext.currentUserId();

// 方法级鉴权（权限码由 IAM 写入 Redis）
@PreAuthorize("hasAuthority('order:order:list')")
```

### 3.4 接入自检

1. 启动日志中能看到 `CommonSecurityAutoConfiguration` 生效；未自定义 `SecurityFilterChain` 时默认链生效。
2. 不带 token 访问非白名单接口返回 401 且响应体为 `Result` JSON。
3. 带合法 access token 访问 `@PreAuthorize` 接口，权限码可从 Redis 读到，否则返回 403。
4. `/v3/api-docs` 可访问（开发期），`knife4j` 文档可打开。
5. 需要审计 SQL 的服务确认 `kemall.common.data.tenant.enabled` 是否真的要开启（默认关闭）。

## 4. 全量配置项总表

| 配置键 | 类型 | 默认值 | 说明 | 所属模块 |
| --- | --- | --- | --- | --- |
| `kemall.security.filter-enabled` | boolean | `true` | 是否创建 `JwtAuthenticationFilter`、默认 `SecurityFilterChain` 及 401/403 处理器（`@ConditionalOnProperty`，`matchIfMissing=true`） | common-security |
| `kemall.security.method-security.enabled` | boolean | `true` | 是否启用 `@EnableMethodSecurity`（`@ConditionalOnProperty`，`matchIfMissing=true`） | common-security |
| `kemall.security.white-list` | List&lt;String&gt; | 空列表 | 放行路径（Ant 风格），逐个 `requestMatchers` 后 `permitAll()` | common-security |
| `kemall.security.jwt.secret` | String | 无（不配置则启动失败） | Base64 编码的 HMAC 密钥，按环境注入 | common-security |
| `kemall.security.jwt.issuer` | String | `iam` | 签发者，`requireIssuer` 强校验 | common-security |
| `kemall.security.jwt.audience` | String | `kemall-api` | 受众，`requireAudience` 强校验 | common-security |
| `kemall.security.jwt.access-expiration` | long | `1800` | Access Token 有效期（秒）；验签侧不读取，供签发方使用 | common-security |
| `kemall.security.jwt.refresh-expiration` | long | `604800` | Refresh Token 有效期（秒）；验签侧不读取，供签发方使用 | common-security |
| `kemall.common.openapi.enabled` | boolean | `true` | 是否装配公共 `OpenAPI` Bean（`@ConditionalOnProperty`，`matchIfMissing=true`） | common-web |
| `kemall.common.openapi.title` | String | 无（缺省取 `spring.application.name`，再缺省 `Kemall API`） | 文档标题 | common-web |
| `kemall.common.openapi.description` | String | `""` | 文档描述 | common-web |
| `kemall.common.openapi.version` | String | `1.0.0` | 文档版本 | common-web |
| `kemall.common.openapi.server-url` | String | 无 | 配置后写入 `OpenAPI.servers` | common-web |
| `kemall.common.data.tenant.enabled` | boolean | `false` | 是否启用 MyBatis-Plus 租户拦截器；IAM 等服务不启用 | common-data |
| `kemall.common.data.tenant.ignore-tables` | List&lt;String&gt; | 空列表 | 不做租户过滤的表名（精确匹配） | common-data |

其余第三方配置（`spring.data.redis.*`、`spring.jackson.*`、`knife4j.*`）由对应 starter 消费，不属于本模块的 `@ConfigurationProperties`。

## 5. 复用注意事项与常见坑

1. 网关不要引 `common-security`/`common-web`/`common-data`，它们都是 Servlet 栈；网关只引 `common-contract`，用其中 `JwtClaimsParser` 做第一道验签。
2. `common-security` 会传递引入 `spring-boot-starter-security`，Spring Boot 默认安全链会被本模块的链替换（`@ConditionalOnMissingBean`）；若服务自定义了 `SecurityFilterChain`，默认链整体退让，此时记得自行插入 `JwtAuthenticationFilter` 或把 `filter-enabled` 关掉并自建认证。
3. JWT 密钥必须各服务、网关、签发方完全一致；轮换密钥会使所有存量 token 立即失效。密钥只通过环境变量/配置中心注入。
4. `JwtAuthenticationFilter` 只在 `Authorization: Bearer xxx` 存在时建立认证；白名单接口即使携带 token 也会被认证（过滤器先于授权执行）。未认证时 `UserContext.required()` 会抛 `IllegalStateException`，业务代码请优先用 `UserContext.current()`。
5. 过滤器只做 token 内 claim 的交叉校验（`X-User-Id`），不会读取 `X-Tenant-Id` 等其他网关头；`LoginUser` 的租户/店铺/会员字段全部来自 token。
6. 权限采用懒加载：没有 `@PreAuthorize` 的接口不会访问 Redis；同一请求内只加载一次。加载失败按 fail-close 返回空权限，表现为 403 而非 500。
7. Redis 权限 key 依赖全局版本号 `iam:perm:version`。权限变更后版本号递增，旧版本条目自然失效；各服务只读不写。
8. `@PreAuthorize` 依赖 `kemall.security.method-security.enabled=true`；同类内部自调用不会触发方法级鉴权。
9. `common-data` 的 `MybatisPlusInterceptor` 是 `@ConditionalOnMissingBean`，服务一旦自定义同名 Bean，分页与租户拦截都会丢失。
10. 分页拦截器硬编码 `DbType.MYSQL`；切换数据库需自行覆盖 `MybatisPlusInterceptor`。
11. 生产包通过 `spring-boot-maven-plugin` 的 `repackage` 配置排除 `com.github.xiaoymin`、`org.springdoc`，因此生产 jar 中 knife4j/springdoc 类不存在，`/doc.html` 与 `/v3/api-docs` 不可用；`spring-boot:run` 开发态不受影响。`OpenApiAutoConfiguration` 有 `@ConditionalOnClass(OpenAPI.class)`，缺类时静默跳过。
12. `GlobalExceptionHandler` 是全局 `@RestControllerAdvice`；服务自定义 Advice 处理同一异常类型时请加 `@Order`，避免处理器选择不确定。
13. `UserContext` 基于 `ThreadLocal`，异步线程/线程池中取不到；需要跨线程请显式传递 `LoginUser`。
14. 错误码 `ErrorCodeSegment.COMMON` 与 `ErrorCodeSegment.TRADE` 当前同为 `40000`（见 [common-contract](./common-contract.md)），新增业务码时注意避免冲突。
15. `kemall.common.openapi.enabled` 只控制公共 `OpenAPI` Bean；若要彻底关闭文档端点，还需 knife4j/springdoc 自身的开关或直接排除依赖。
