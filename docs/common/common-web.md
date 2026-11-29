# common-web 使用说明

`common-web` 提供所有 Servlet 微服务共用的 Web 横切能力：统一异常处理、Jackson 时间格式、OpenAPI/knife4j 基础配置。依赖 `common-contract`、`spring-boot-starter-web`、`spring-boot-starter-validation`、`spring-security-core`、`knife4j-openapi3-jakarta-spring-boot-starter`。

自动配置注册（`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`）：

```text
com.kemall.common.web.config.CommonWebAutoConfiguration
com.kemall.common.web.config.JacksonAutoConfiguration
com.kemall.common.web.config.OpenApiAutoConfiguration
```

三个配置互不依赖，均无需手写 `@Import`。

## 1. CommonWebAutoConfiguration

```java
@AutoConfiguration
public class CommonWebAutoConfiguration {

    @Bean
    public GlobalExceptionHandler commonGlobalExceptionHandler() {
        return new GlobalExceptionHandler();
    }
}
```

唯一职责是注册全局异常处理器 `GlobalExceptionHandler`（`@RestControllerAdvice`）。该 Bean 没有 `@ConditionalOnMissingBean`，因此服务不要重复注册同类 Bean；如确有需要，请用 `@Order` 明确优先级。

## 2. GlobalExceptionHandler 异常映射表

`com.kemall.common.web.error.GlobalExceptionHandler`，使用 `@RestControllerAdvice` + `@Slf4j`。所有响应均为 `Result` 结构。

| 捕获异常 | HTTP 状态 | code | msg | data | 日志 |
| --- | --- | --- | --- | --- | --- |
| `BusinessException` | `e.httpStatus()`（由 `ErrorCode` 推导；`errorCode == null` 时为 500） | `e.getCode()`（null 时为 50000） | `e.getMessage()` | `null` | `isExpected()` 为 true 时 warn，否则 error |
| `BindException` | 400 | 40000 | 首个字段错误消息；无错误时 `参数校验失败` | `List<FieldErrorDetail>` | 无显式日志 |
| `ConstraintViolationException` | 400 | 40000 | 首个约束错误消息；无错误时 `参数校验失败` | `List<FieldErrorDetail>` | 无显式日志 |
| `MissingServletRequestParameterException` | 400 | 40000 | `参数校验失败` | `null` | warn `[REQ] 参数错误` |
| `MethodArgumentTypeMismatchException` | 400 | 40000 | `参数校验失败` | `null` | 同上 |
| `HttpMessageNotReadableException` | 400 | 40000 | `参数校验失败` | `null` | 同上 |
| `IllegalArgumentException` | 400 | 40000 | `参数校验失败` | `null` | 同上 |
| `AccessDeniedException` | 403 | 40300 | `无访问权限` | `null` | warn `[SEC] 权限不足` |
| `DuplicateKeyException` | 409 | 40900 | `数据冲突` | `null` | warn `[DB] 唯一约束冲突` |
| `Exception` | 500 | 50000 | `系统繁忙，请稍后再试` | `null` | error `[SYS]` 带堆栈 |

`FieldErrorDetail` 是处理器内部 record：

```java
public record FieldErrorDetail(String field, String message) {}
```

- `BindException` 的 `field` 取 `FieldError.getField()`；
- `ConstraintViolationException` 的 `field` 取 `violation.getPropertyPath().toString()`。

`BusinessException` 的上下文日志会脱敏：key 中含 `password`、`secret`、`token`（忽略大小写）时，值替换为 `***`。

补充说明：

- `BusinessException` 带 `errorCode` 时，HTTP 状态由 `ErrorCode.httpStatus()` 按码段推导（400/401/403/404/409/429/500，其余 400）。
- `@PreAuthorize` 校验失败抛出的 `AccessDeniedException` 会进入本处理器，返回 403 `Result`；过滤链层面的拒绝由 `KemallAccessDeniedHandler` 直接写响应，两者 body 一致。
- `Exception` 兜底会打印完整堆栈，便于定位；不要用它包裹可预期错误，应改用 `BusinessException`。

## 3. JacksonAutoConfiguration

```java
@AutoConfiguration
public class JacksonAutoConfiguration {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer commonJacksonCustomizer() {
        return builder -> builder
                .serializerByType(LocalDateTime.class, new LocalDateTimeSerializer(DATE_TIME))
                .serializerByType(LocalDate.class, new LocalDateSerializer(DATE))
                .serializerByType(LocalTime.class, new LocalTimeSerializer(TIME))
                .deserializerByType(LocalDateTime.class, new LocalDateTimeDeserializer(DATE_TIME))
                .deserializerByType(LocalDate.class, new LocalDateDeserializer(DATE))
                .deserializerByType(LocalTime.class, new LocalTimeDeserializer(TIME));
    }
}
```

统一格式：

| 类型 | 序列化 | 反序列化 | 格式 |
| --- | --- | --- | --- |
| `LocalDateTime` | `LocalDateTimeSerializer` | `LocalDateTimeDeserializer` | `yyyy-MM-dd HH:mm:ss` |
| `LocalDate` | `LocalDateSerializer` | `LocalDateDeserializer` | `yyyy-MM-dd` |
| `LocalTime` | `LocalTimeSerializer` | `LocalTimeDeserializer` | `HH:mm:ss` |

注意：

- 通过 `Jackson2ObjectMapperBuilderCustomizer` 定制 Spring Boot 构建的 `ObjectMapper`；自行 `new ObjectMapper()` 的地方不会生效。
- 该定制器不设置 `spring.jackson.*`，服务仍可通过 Boot 属性控制其他 Jackson 行为；日期格式以本模块为准。
- 该 Bean 没有条件注解，服务如需全局不同格式，应覆盖整个 `ObjectMapper` 或提供自己的定制器并注意顺序。

## 4. OpenApiAutoConfiguration 与 OpenApiProperties

### 4.1 生效条件

```java
@AutoConfiguration
@ConditionalOnClass(OpenAPI.class)
@ConditionalOnProperty(prefix = "kemall.common.openapi", name = "enabled",
        havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(OpenApiProperties.class)
public class OpenApiAutoConfiguration { ... }
```

- classpath 必须存在 `io.swagger.v3.oas.models.OpenAPI`（由 knife4j starter 传递的 springdoc 提供）。
- `kemall.common.openapi.enabled` 默认 true。
- 生产 jar 剔除了 `com.github.xiaoymin`、`org.springdoc`，类不存在时本配置静默跳过，不会导致启动失败。

### 4.2 生成的 OpenAPI 内容

| 部分 | 来源 |
| --- | --- |
| `info.title` | `OpenApiProperties.title`；为空时取 `spring.application.name`，再为空取 `Kemall API` |
| `info.description` | `OpenApiProperties.description` |
| `info.version` | `OpenApiProperties.version` |
| `components.securitySchemes.bearerAuth` | HTTP Bearer，`bearerFormat=JWT` |
| 全局 `security` | 引用 `bearerAuth` |
| `servers` | 仅当 `serverUrl` 非空时追加 |

常量 `OpenApiAutoConfiguration.BEARER_SCHEME = "bearerAuth"`。

### 4.3 配置项

前缀 `kemall.common.openapi`：

| 配置键 | 类型 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `kemall.common.openapi.enabled` | boolean | `true` | 是否装配公共 `OpenAPI` Bean；不控制 springdoc 端点本身 |
| `kemall.common.openapi.title` | String | 无 | 文档标题，缺省回落到 `spring.application.name` |
| `kemall.common.openapi.description` | String | `""` | 文档描述 |
| `kemall.common.openapi.version` | String | `1.0.0` | 文档版本 |
| `kemall.common.openapi.server-url` | String | 无 | 服务地址，配置后写入 `servers` |

```yaml
spring:
  application:
    name: iam-service

kemall:
  common:
    openapi:
      enabled: true
      title: IAM 服务接口文档
      description: 身份与权限管理
      version: 1.0.0
      server-url: http://localhost:8081

knife4j:
  enable: true
  setting:
    language: zh_cn
```

`OpenApiProperties.enabled` 字段存在且默认 true，但代码中真正的门控是同一配置键上的 `@ConditionalOnProperty`；字段本身仅参与绑定。若要关闭文档端点，仅设置该键不足以禁用 springdoc/knife4j 端点，需配合 knife4j 自身开关或移除依赖。

## 5. knife4j / springdoc 集成方式

- 依赖由 root `pom.xml` 的 `dependencyManagement` 管理：`knife4j-openapi3-jakarta-spring-boot-starter` 4.5.0，`common-web` 直接引入，业务服务无需再声明。
- 接口文档路径使用 springdoc 默认值：`/v3/api-docs`、`/v3/api-docs/**`、`/swagger-ui/**`、`/doc.html`、`/webjars/**`。
- 这些路径默认**不在**认证白名单内，需要在各服务 `kemall.security.white-list` 中添加（参考 iam-service 的配置）。
- 网关聚合（knife4j gateway discover）属于网关侧配置，不在此模块；下游服务只需保证 `/v3/api-docs` 可访问。

## 6. 生产包排除依赖的机制与影响

根 `pom.xml` 对 `spring-boot-maven-plugin` 的 `repackage` 执行做了配置：

```xml
<plugin>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-maven-plugin</artifactId>
    <executions>
        <execution>
            <id>repackage</id>
            <configuration>
                <excludeGroupIds>com.github.xiaoymin,org.springdoc</excludeGroupIds>
            </configuration>
        </execution>
    </executions>
</plugin>
```

机制：

- 仅影响 `repackage` 生成的 fat jar（`mvn package`/`mvn install`），把 knife4j 与 springdoc 的 jar 从 `BOOT-INF/lib` 中剔除。
- `spring-boot:run` 的开发期类路径不受影响，本地调试文档正常。
- 编译期依赖仍在，代码可正常引用 `OpenAPI` 等类型。

影响：

1. 生产包启动后不存在 `OpenAPI` 类，`OpenApiAutoConfiguration` 因 `@ConditionalOnClass` 不生效。
2. `/doc.html`、`/v3/api-docs` 在生产环境不可用（404），无需担心文档泄露。
3. `knife4j.*` 配置在生产环境不会报错但无效果。
4. 如果服务自己写了强依赖 `OpenAPI` 类型且未加条件判断的 `@Configuration`，生产包启动会 `ClassNotFoundException`；自定义文档配置请加 `@ConditionalOnClass`。

## 7. 接入方式

```xml
<dependency>
    <groupId>com.kemall</groupId>
    <artifactId>common-web</artifactId>
    <version>${project.version}</version>
</dependency>
```

只需配置 `spring.application.name`，即可获得：

- 全局异常处理；
- 统一日期时间格式；
- Bearer 认证方案的 OpenAPI 文档。

如需自定义文档标题或描述，增加 `kemall.common.openapi.*` 配置即可；如需自定义 `OpenAPI` Bean，建议先设置 `kemall.common.openapi.enabled: false` 关闭公共 Bean 再定义。公共配置未加 `@ConditionalOnMissingBean`，同时存在两个 `OpenAPI` Bean 会导致文档装配出现多个候选。

## 8. 常见问题

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 异常返回 HTML 错误页 | 请求未进入 MVC（如过滤器直接拒绝），或容器错误页覆盖 | 检查安全链；确认异常发生在 Controller 层 |
| 日期返回 ISO 格式 | 自定义了 `ObjectMapper` 或注册了 `JavaTimeModule` 覆盖 | 使用 Boot 的 `Jackson2ObjectMapperBuilder` |
| 参数校验错误 data 为空 | 校验异常不是 `BindException`/`ConstraintViolationException`（如 `HttpMessageNotReadableException`） | 该分支不返回明细，属预期 |
| `/v3/api-docs` 401 | 未加入 `kemall.security.white-list` | 添加文档相关路径 |
| 生产环境文档接口 404 | repackage 排除了 knife4j/springdoc | 预期行为，开发期使用 |
| 自定义 `OpenAPI` 后文档异常 | 公共配置已注册 `commonOpenAPI`，出现多个候选 | 设置 `kemall.common.openapi.enabled: false` 后自定义 |
| 业务异常返回 500 | `BusinessException` 未携带 `ErrorCode` | 构造时传入明确的 `ErrorCode` |
