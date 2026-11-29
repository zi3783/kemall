# Kemall 项目总览

## 1. 项目定位

Kemall 是基于 Spring Boot 3 / Spring Cloud 的多租户电商后端工程。当前构建的模块为公共基础库 `common`、统一入口 `gateway` 与身份权限服务 `iam-service`；仓库根目录下的 `kemall-account`、`kemall-cart`、`kemall-trade` 等目录尚未纳入根 pom，不参与当前构建。

### 技术栈版本

| 组件 | 版本 | 说明 |
| --- | --- | --- |
| Java | 17 | 生效编译级别（spring-boot-starter-parent 的 `maven.compiler.release=17` 覆盖根 pom 的 source/target=21） |
| Spring Boot | 3.2.11 | 根 pom parent |
| Spring Cloud | 2023.0.3 | `spring-cloud-dependencies` |
| Spring Cloud Alibaba | 2023.0.3.1 | `spring-cloud-alibaba-dependencies` |
| Nacos | 外部部署 | 服务注册与发现，地址由 `ke.addr` 提供 |
| MyBatis-Plus | 3.5.15 | 数据访问 |
| MySQL Connector/J | 9.1.0 | 数据库驱动 |
| Druid | 1.2.23 | 连接池（版本已管理） |
| Redisson | 4.5.0 | IAM Redis 客户端 |
| jjwt | 0.12.6 | JWT 签发与验签 |
| Knife4j | 4.5.0 | 接口文档与网关聚合 |
| MapStruct | 1.6.3 | 对象映射 |
| Lombok | 随 Spring Boot 管理 | 编译期简化代码 |

Seata 2.5.0、Dubbo 3.2.7、xxl-job 3.1.1、Elasticsearch Java 8.13.3 目前仅在根 pom 中做版本管理，当前模块未启用。

### 服务端口

| 服务 | 端口 | 应用名 |
| --- | --- | --- |
| gateway | 8081 | `gateway` |
| iam-service | 8082 | `iam-service` |

## 2. 模块地图

```mermaid
graph TD
    K[kemall 1.0-SNAPSHOT<br/>聚合 pom] --> C[common<br/>聚合 pom]
    K --> G[gateway<br/>8081]
    K --> I[iam-service<br/>聚合 pom]

    C --> CC[common-contract<br/>纯契约]
    C --> CW[common-web<br/>Web 横切]
    C --> CS[common-security<br/>第二重认证]
    C --> CD[common-data<br/>数据层横切]

    I --> IA[iam-api<br/>DTO 与接口契约]
    I --> IS[iam-server<br/>8082]

    G --> CC
    IA --> CC
    IS --> IA
    IS --> CW
    IS --> CS
    IS --> CD
    CW --> CC
    CS --> CC
    CD --> CC
    CD --> CS
```

各模块职责：

| 模块 | 职责 |
| --- | --- |
| [common/common-contract](common/README.md) | 统一返回 `Result`、分页、错误码、业务异常、JWT 验签原语 `JwtClaimsParser`、请求头与 Redis key 契约，无 Spring 依赖 |
| common/common-web | 全局异常处理、参数校验、Jackson 时间格式、OpenAPI 基础配置 |
| common/common-security | 第二重 JWT 认证过滤器、`LoginUser` / `UserContext`、懒加载权限、401/403 处理 |
| common/common-data | MyBatis-Plus 分页、字段自动填充、可选租户拦截器 |
| [gateway](gateway/README.md) | 路由、第一重 JWT 认证、会话吊销校验、上下文头注入、文档聚合 |
| iam-service/iam-api | 认证、用户、租户、权限等 DTO 契约 |
| [iam-service/iam-server](iam/iam-service.md) | 认证签发、会话管理、用户与权限业务实现 |

## 3. 本地启动顺序与环境依赖

### 3.1 基础设施

| 依赖 | 默认地址 | 配置方式 |
| --- | --- | --- |
| Nacos | `172.24.223.134:8848`（dev） | `ke.addr`；网关默认回退 `127.0.0.1` |
| MySQL | `172.24.223.134:3306`，库 `iam_db` | iam-service 的 `spring.datasource.*` |
| Redis | `172.24.223.134:6379`，db `0` | 网关与 IAM 的 `spring.data.redis.*` |

`ke.addr` 由 `application-dev.yaml` 提供，也可通过启动参数 `--ke.addr=<host>` 或环境变量 `KE_ADDR` 覆盖。网关的 Nacos / Redis 地址带有 `127.0.0.1` 默认值，IAM 的数据库与 Redis 地址没有默认值，必须显式提供。

数据库账号、密码与 JWT 密钥均属于敏感配置，仓库内仅保留开发占位值，生产环境必须按环境变量或外部配置注入，禁止使用仓库默认值。

### 3.2 启动顺序

1. 启动 Nacos（8848）。
2. 启动 MySQL（3306，创建 `iam_db` 并完成建表）。
3. 启动 Redis（6379）。
4. 启动 iam-service（8082），确认已注册到 Nacos。
5. 启动 gateway（8081），确认已注册到 Nacos。

启动后访问：

- 网关文档聚合：`http://127.0.0.1:8081/doc.html`
- IAM 文档：`http://127.0.0.1:8082/doc.html`
- 业务接口入口：`http://127.0.0.1:8081/api/iam/v1/...`

### 3.3 开发期运行

```bash
# 先在根目录安装全部模块（供后续单模块启动引用）
mvn -q clean install -DskipTests

# 启动 IAM
mvn -pl iam-service/iam-server spring-boot:run

# 启动网关（另开终端）
mvn -pl gateway spring-boot:run
```

## 4. 构建与打包

```bash
# 全量构建
mvn clean package

# 仅构建某个服务及其依赖
mvn -pl gateway -am clean package
mvn -pl iam-service/iam-server -am clean package
```

产物为 Spring Boot fat jar，例如：

- `gateway/target/gateway-1.0-SNAPSHOT.jar`
- `iam-service/iam-server/target/iam-server-1.0-SNAPSHOT.jar`

运行：

```bash
java -jar gateway/target/gateway-1.0-SNAPSHOT.jar --ke.addr=<host>
java -jar iam-service/iam-server/target/iam-server-1.0-SNAPSHOT.jar --ke.addr=<host>
```

### 生产包不含文档依赖

根 pom 在 `pluginManagement` 中为 `spring-boot-maven-plugin` 的 `repackage` 配置了：

```xml
<excludeGroupIds>com.github.xiaoymin,org.springdoc</excludeGroupIds>
```

因此 `package` 生成的 fat jar 不包含 Knife4j / springdoc 依赖，接口文档能力不进入生产包；依赖仍参与编译和 `spring-boot:run` 的开发类路径。生产环境应关闭文档聚合相关配置。

## 5. 文档导航

| 文档 | 内容 |
| --- | --- |
| [公共模块](common/README.md) | `common-contract` / `common-web` / `common-security` / `common-data` 的契约与自动装配 |
| [IAM 服务](iam/iam-service.md) | 认证、Token 签发、会话、用户、租户与权限模型 |
| [网关](gateway/README.md) | 请求链路、鉴权细节、路由表、Nacos 与 locator、文档聚合、配置与排错 |
