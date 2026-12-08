# 商品内部 RPC 契约（product-service）

面向**内部微服务**的 Dubbo 只读契约，供其他服务（当前为 `cart-service`）批量查询 SKU 快照。**不经过网关、不对外暴露**，仅供内网服务间调用。

- 提供方：`product-service`（Dubbo 协议，端口 `20881`）
- 契约模块：`product-service/product-api`（`com.kemall.product.api.rpc`）
- 实现位置：`product-server` 的 query 限界上下文入口层 `query.adapter.rpc.ProductCatalogRpcServiceImpl`
- 鉴权：复用 `common-security` 的 RPC 入口（token 透传 + Provider 侧重建上下文），详见 [common-security · Dubbo RPC 入口安全](../common/common-security.md#17-dubbo-rpc-入口安全rpc-子包)
- 关联文档：[消费者商品接口（HTTP）](./product-consumer-api.md) · [购物车服务](../cart/cart-service.md)

## 1. 与 HTTP 接口的区别

| 维度 | HTTP 消费者接口 | 内部 RPC 契约 |
| --- | --- | --- |
| 协议 | Spring MVC / HTTP | Dubbo（默认 dubbo 协议） |
| 暴露范围 | 经网关 `/api/product/**` 对外 | 仅内网 Dubbo 端口 `20881` |
| 鉴权 | 匿名（白名单） | 登录态透传；无 token 的内部调用放行 |
| 用途 | 商品详情页、SKU 列表、分类树 | 服务间批量查 SKU 快照（如购物车校验） |
| 数据口径 | 只返回上架商品 | 返回快照 + 状态字段，由调用方判定可用性 |

## 2. 接口定义

```java
package com.kemall.product.api.rpc;

public interface ProductCatalogRpcService {

    List<ProductSkuSnapshotRpcInfo> batchGetSkuSnapshots(List<Long> skuIds);
}
```

| 元素 | 值 |
| --- | --- |
| 全限定接口名 | `com.kemall.product.api.rpc.ProductCatalogRpcService` |
| 方法 | `batchGetSkuSnapshots(List<Long> skuIds)` |
| Provider 注解 | `@DubboService(interfaceClass = ProductCatalogRpcService.class)` |
| 只读 | 是（不修改任何数据，可安全重试） |
| 幂等 | 是（相同入参返回相同快照，价格等以库内当前值为准） |

## 3. 入参与约束

| 参数 | 类型 | 说明 |
| --- | --- | --- |
| `skuIds` | `List<Long>` | SKU ID 集合，建议去重后传入 |

约束：

- **单次最多 200 条**。超过时 Provider 直接抛 `IllegalArgumentException("skuIds exceed limit 200")`，用于防止调用方一次塞入数千条打爆 Provider JVM。调用方应自行分片（推荐 100 条/片）。
- **已删除 / 不存在的 SKU 不出现在返回结果中**。调用方据此判定该 SKU 失效，不要假设返回数量与入参一致。
- 空集合返回空列表。

## 4. 返回对象 ProductSkuSnapshotRpcInfo

`com.kemall.product.api.rpc.ProductSkuSnapshotRpcInfo`，实现 `Serializable`。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `skuId` | Long | SKU ID |
| `spuId` | Long | 所属 SPU ID |
| `tenantId` | Long | SKU 所属租户 |
| `shopId` | Long | SKU 所属店铺 |
| `skuName` | String | SKU 名称 |
| `specJson` | String | SKU 规格 JSON 原文，如 `{"color":"black","size":"s"}` |
| `salePrice` | Long | 销售价，最小货币单位（分） |
| `currency` | String | 币种（ISO 4217） |
| `skuStatus` | Integer | `1` 启用 / `0` 禁用 |
| `spuName` | String | SPU 名称 |
| `mainImage` | String | 主图 URL |
| `spuStatus` | Integer | `0` 草稿 / `1` 上架 / `2` 下架；`null` 表示 SPU 不存在或已删除 |
| `spuTenantId` | Long | SPU 所属租户 |
| `spuShopId` | Long | SPU 所属店铺 |

### 4.1 状态语义

调用方通常按以下顺序判定商品是否可用（`cart-service` 的 `CartValidationDomainService` 即此规则）：

1. SKU 不在返回结果中 → SKU 不存在 / 已删除；
2. `tenantId` / `shopId` 与调用方上下文不一致 → 归属不符；
3. `skuStatus != 1` → SKU 已禁用；
4. `spuId` 与调用方记录不一致 → SKU-SPU 关系不符；
5. `spuStatus == null` → SPU 不存在 / 已删除；
6. `spuTenantId` / `spuShopId` 与上下文不一致 → SPU 归属不符；
7. `spuStatus != 1` → SPU 下架 / 未上架；
8. `currency` 与调用方不一致 → 币种不符；
9. `salePrice` 与调用方快照不同 → 价格发生变化（需刷新快照）。

## 5. 错误与降级

| 场景 | Provider 行为 | 调用方建议 |
| --- | --- | --- |
| `skuIds.size() > 200` | 抛 `IllegalArgumentException` | 分片后再调用 |
| token 无效（过期 / 签名错 / 用途不符） | `TokenAuthenticationFilter` 抛 `RpcException` | 快速失败，不降级匿名 |
| 无 token（内部调用） | 放行 | 由方法级 `@PreAuthorize` / `UserContext` 兜底 |
| Provider 不可达 / 超时 | Consumer 侧抛 `RpcException` | 视业务决定降级；`cart-service` 降级为空快照，按 fail-close 判为不可售 |

> `cart-service` 的适配器 `ProductCatalogGatewayRpcAdapter` 使用 `@DubboReference(check = false, retries = 0, timeout = 3000)`，捕获 `RpcException` 后返回空 Map，避免下游抖动放大。

## 6. Provider 实现结构

```text
product-server
└── query（限界上下文）
    ├── adapter.rpc.ProductCatalogRpcServiceImpl   @DubboService，仅做协议转换
    │        └─ 调 application.service.SkuSnapshotQueryAppService
    ├── application.service.SkuSnapshotQueryAppService   编排 SkuRepository + SpuRepository
    ├── application.view.SkuSnapshot              内部视图，映射为 ProductSkuSnapshotRpcInfo
    ├── sku.domain.repository.SkuRepository         + findByIdsGlobal
    └── spu.domain.repository.SpuRepository         + findByIdsGlobal
```

与 HTTP 入口 `query.controller.PlatformSpuController` **对称**：RPC 入口只负责协议适配，不直接依赖 Mapper / PO，业务编排在 AppService。

## 7. Dubbo 配置（product-server）

```yaml
dubbo:
  application:
    name: product-service
  registry:
    address: nacos://${ke.addr:127.0.0.1}:8848
  protocol:
    name: dubbo
    port: 20881              # Provider 固定端口
    threadpool: virtual      # Dubbo 3.3.6 原生虚拟线程
  provider:
    filter: -authenticationResolver,-authenticationExceptionTranslator
  consumer:
    filter: -authenticationPrepare,-contextHolderParametersSelectedTransfer
```

> 必须排除 Dubbo 内置的 spring-security filter：其默认会序列化整个 `SecurityContext`，Provider 反序列化 `KemallAuthentication` 时不在 Jackson allowlist 会抛异常。本模块只透传 rawToken，详见 [common-security · 17.6](../common/common-security.md#176-必须禁用-dubbo-内置的-spring-security-filter)。

依赖（`product-server/pom.xml`，必须显式版本，根 pom 不 import dubbo-bom）：

```xml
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

## 8. 消费方接入示例

1）引入契约模块与 Dubbo starter（以 `cart-service` 为例）：

```xml
<dependency>
    <groupId>com.kemall</groupId>
    <artifactId>product-api</artifactId>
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
private ProductCatalogRpcService productCatalogRpcService;

public Map<Long, ProductSkuSnapshot> getSnapshots(Collection<Long> skuIds) {
    // 分片（≤100/片）后调用，RpcException 降级为空 Map（fail-close）
}
```

## 9. 本地调试

1. 启动 Nacos（8848）与 MySQL（`product_db`）。
2. 启动 `product-service`（8083）。确认日志包含 Dubbo Provider 在 `20881` 暴露 `ProductCatalogRpcService`，且在 Nacos 看到 `product-service` 的 provider 元数据。
3. 启动消费方（如 `cart-service` 8086），其 Consumer 会订阅该 Provider。
4. 触发消费方调用（如查询购物车详情）：Provider 侧应能看到调用日志；携带登录态时，Provider 方法体内 `UserContext` 可拿到用户信息。

排错：

| 现象 | 原因 | 处理 |
| --- | --- | --- |
| 启动即报 `The class ... KemallAuthentication ... is not in the allowlist` | 未排除 Dubbo 内置 spring-security filter | 按第 7 节配置 `dubbo.provider.filter` / `dubbo.consumer.filter` |
| Consumer 调用超时 / `No provider available` | Provider 未注册到 Nacos 或端口不通 | 检查 Nacos 注册、`20881` 网络连通性 |
| 返回结果缺少某个 SKU | 该 SKU 已删除 | 属正常语义，调用方按失效处理 |
| 抛 `skuIds exceed limit 200` | 单次入参超过 200 | 分片后重试 |
