# Kemall 项目总览

## 1. 项目定位

Kemall 是基于 Spring Boot 3 / Spring Cloud 的多租户电商后端工程。当前构建的模块为公共基础库 `common`、统一入口 `gateway`、身份权限服务 `iam-service`、商品服务 `product-service`、购物车服务 `cart-service`、搜索服务 `search-service`、数据同步服务 `data-sync-service`、库存服务 `inventory-service`、交易服务 `trace-service`、支付服务 `pay-service` 与履约服务 `fulfill-service`；仓库根目录下的 `kemall-account`、`kemall-trade` 等目录尚未纳入根 pom，不参与当前构建。

### 技术栈版本

| 组件 | 版本 | 说明 |
| --- | --- | --- |
| Java | 21 | 根 pom `maven.compiler.release=21`，全模块按 JDK 21 编译 |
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
| Elasticsearch Java | 8.13.3 | search-service / data-sync-service |
| Spring Kafka | 随 Spring Boot 管理 | data-sync-service 消费 Canal 消息 |
| MapStruct | 1.6.3 | 对象映射 |
| Lombok | 随 Spring Boot 管理 | 编译期简化代码 |

Seata 2.5.0 已在 trace-service 启用（下单 TCC：库存预占 + 订单落库，pay-service 不参与全局事务）；xxl-job 3.1.1 仅在根 pom 中做版本管理，当前模块未启用。Dubbo 3.3.6 在 product-service / inventory-service / trace-service / pay-service（Provider）与 trace-service / cart-service（Consumer）启用，登录态经 common-security 的 rpc 子包透传；Elasticsearch Java 8.13.3 已用于 search-service 与 data-sync-service；消息队列使用 Spring Kafka（版本由 Spring Boot BOM 管理），交易与支付通过 Outbox + Kafka 做最终一致。

### 服务端口

| 服务 | 端口 | 应用名 |
| --- | --- | --- |
| gateway | 8081 | `gateway` |
| iam-service | 8082 | `iam-service` |
| product-service | 8083 | `product-service` |
| data-sync-service | 8084 | `data-sync-service` |
| search-service | 8085 | `search-service` |
| cart-service | 8086 | `cart-service` |
| inventory-service | 8087（Dubbo 20882） | `inventory-service` |
| trace-service | 8088（Dubbo 20883） | `trace-service` |
| pay-service | 8089（Dubbo 20884） | `pay-service` |
| fulfill-service | 8090 | `fulfill-service` |
| seckill-service | 8095 | `seckill-service` |

## 2. 模块地图

```mermaid
graph TD
    K[kemall 1.0-SNAPSHOT<br/>聚合 pom] --> C[common<br/>聚合 pom]
    K --> G[gateway<br/>8081]
    K --> I[iam-service<br/>聚合 pom]
    K --> P[product-service<br/>聚合 pom]
    K --> S[search-service<br/>聚合 pom]
    K --> D[data-sync-service<br/>8084]
    K --> CT[cart-service<br/>聚合 pom]
    K --> IV[inventory-service<br/>8087 / Dubbo 20882]
    K --> TR[trace-service<br/>8088 / Dubbo 20883]
    K --> PY[pay-service<br/>8089 / Dubbo 20884]
    K --> FF[fulfill-service<br/>8090]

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
    P --> CW
    S --> CW
    CW --> CC
    CS --> CC
    CD --> CC
    CD --> CS

    CT --> CTA[cart-api]
    CT --> CTS[cart-server<br/>8086]
    CTA --> CC
    CTS --> CW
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
| product-service/product-server | SPU / SKU / 媒体 / 属性 / 规格 / 分类管理，消费者商品详情、SKU 与分类树，内部 Dubbo SKU 快照查询 |
| [search-service/search-server](search/search-api.md) | 基于 ES 的商品搜索与搜索补全 |
| [data-sync-service](sync/data-sync-service.md) | 消费 Canal Kafka 消息，组装商品文档写入 ES，并提供每日对账与全量重建 |
| [inventory-service](inventory/inventory-service.md) | 库存、预占、流水与操作幂等（Dubbo Provider） |
| [trace-service](trace/trace-service.md) | 下单 TCC、订单/订单组查询、C 端发起支付、取消、SKU 部分退款、履约签收、Outbox 投递 |
| [pay-service](pay/pay-service.md) | 支付单与支付执行尝试、退款单与退款执行尝试、桩支付通道、Outbox 投递 |
| [fulfill-service](fulfill/fulfill-service.md) | 消费订单已支付事件建履约单、履约查询、创建发货单（拆包）、确认发货、物流轨迹（手工/同步/回调）、确认签收与 Outbox 事件回投 |

## 3. 本地启动顺序与环境依赖

### 3.1 基础设施

| 依赖 | 默认地址 | 配置方式 |
| --- | --- | --- |
| Nacos | `172.24.223.134:8848`（dev） | `ke.addr`；网关默认回退 `127.0.0.1` |
| MySQL | `172.24.223.134:3306`，库 `iam_db` / `inventory_db` / `trade_db` / `pay_db` / `fulfill_db` / `aftersale_db` / `account_db` / `marketing_db` | 各服务 `spring.datasource.*` |
| MySQL | `172.24.223.134:3307`，库 `product_db` | product-service / data-sync-service 的 `spring.datasource.*` |
| Kafka | `172.24.223.134:9092`，Topic `product_sync_version`（同步）、`trade-order-payment-create` / `trade-order-timeout` / `trade-order-paid` / `trade-order-cancelled` / `pay-order-payment-*` / `pay-order-refund-result`（交易支付）、`seckill-order-created`（秒杀下单）、`fulfillment-order-created` / `fulfillment-order-shipped` / `fulfillment-shipment-created` / `fulfillment-order-received`（履约） | data-sync-service / trace-service / pay-service / fulfill-service / marketing-service 的 `spring.kafka.*` |
| Elasticsearch | `172.24.223.134:9200`，别名 `kemall_spu` | search-service / data-sync-service 的 `kemall.elasticsearch.*` |
| Redis | `172.24.223.134:6379`，db `0` | 网关与 IAM 的 `spring.data.redis.*` |

`ke.addr` 由 `application-dev.yaml` 提供，也可通过启动参数 `--ke.addr=<host>` 或环境变量 `KE_ADDR` 覆盖。网关的 Nacos / Redis 地址带有 `127.0.0.1` 默认值，IAM 的数据库与 Redis 地址没有默认值，必须显式提供。

数据库账号、密码与 JWT 密钥均属于敏感配置，仓库内仅保留开发占位值，生产环境必须按环境变量或外部配置注入，禁止使用仓库默认值。

### 3.2 启动顺序

1. 启动 Nacos（8848）。
2. 启动 MySQL：3306 的 `iam_db` / `inventory_db` / `trade_db` / `pay_db` / `fulfill_db` / `aftersale_db` / `account_db` / `marketing_db`；3307 的 `product_db`（执行各服务 `sql/` 下的建表脚本；交易、支付与履约联调再执行 `pay_test_data.sql`、`trade_test_data.sql`、`fulfill_test_data.sql`）。
3. 启动 Redis（6379）、Kafka（9092）与 Elasticsearch（9200，需安装 IK 分词插件）。
4. 启动 iam-service（8082）、product-service（8083）、search-service（8085）、data-sync-service（8084）、inventory-service（8087）、pay-service（8089）、fulfill-service（8090）、aftersale-service（8091）、account-service（8093）与 **marketing-service（8094）**，确认已注册到 Nacos。
5. 启动 trace-service（8088）：下单链路强依赖 marketing-service，必须在其之后启动。
6. 启动 gateway（8081），确认已注册到 Nacos。

启动后访问：

- 网关文档聚合：`http://127.0.0.1:8081/doc.html`
- IAM 文档：`http://127.0.0.1:8082/doc.html`
- 商品文档：`http://127.0.0.1:8083/doc.html`
- 搜索文档：`http://127.0.0.1:8085/doc.html`
- 交易文档：`http://127.0.0.1:8088/doc.html`
- 支付文档：`http://127.0.0.1:8089/doc.html`
- 履约文档：`http://127.0.0.1:8090/doc.html`
- 业务接口入口：`http://127.0.0.1:8081/api/iam/v1/...`、`http://127.0.0.1:8081/api/product/v1/...`、`http://127.0.0.1:8081/api/search/v1/...`、`http://127.0.0.1:8081/api/trace/v1/...`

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
| [消费者商品接口](product/product-consumer-api.md) | product-service 商品详情、SKU 列表与平台分类树（匿名） |
| [商品内部 RPC 契约](product/product-rpc-api.md) | product-service 的 Dubbo `ProductCatalogRpcService` 批量查询 SKU 快照（内网） |
| [搜索服务接口](search/search-api.md) | search-service 商品搜索与搜索补全（匿名） |
| [购物车服务](cart/cart-service.md) | cart-service 领域模型、15 个接口（含明细增删改）、商品实时校验、结算预览、测试账户与数据准备 |
| [数据同步服务](sync/data-sync-service.md) | Canal → Kafka → ES 同步契约、索引结构、对账与全量重建 |
| [库存服务](inventory/inventory-service.md) | inventory-service 五个子域（仓库 / 库存 / 操作幂等 / 流水 / 预占）、Redisson 并发控制、HTTP 接口、过期预占定时任务、44000 段错误码 |
| [交易服务](trace/trace-service.md) | trace-service 订单/支付记录/退款单模型与状态机、下单 TCC、C 端发起支付、退款两阶段、Outbox 立即投递、45000 段错误码、测试数据 |
| [支付服务](pay/pay-service.md) | pay-service 支付单/执行尝试/退款单/退款尝试、两段事务执行、幂等门闩与加锁顺序、桩通道配置、46000 段错误码、测试数据 |
| [履约服务](fulfill/fulfill-service.md) | fulfill-service 履约单/包裹模型与状态机、ORDER_PAID 建单幂等、履约查询、发货与拆包、确认发货、物流轨迹与回调验签、签收与完成判定、Outbox 事件、47000 段错误码、测试数据 |
| [秒杀服务](seckill/seckill-service.md) | seckill-service 活动与配额管理、发布预热（多库存桶）、限购预占/确认/释放、逐桶原子扣减、请求状态与 Stream 事件、62000 段错误码、Redis Key 契约 |
| [库存内部 RPC 契约](inventory/inventory-rpc-api.md) | inventory-service 的 Dubbo `InventoryStockRpcService` / `InventoryReservationRpcService`（内网，幂等键显式传参） |
| [网关](gateway/README.md) | 请求链路、鉴权细节、路由表、Nacos 与 locator、文档聚合、配置与排错 |
