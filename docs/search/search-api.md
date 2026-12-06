# 搜索服务接口文档（search-service）

面向 C 端的商品搜索与搜索补全。数据来自 Elasticsearch 读写别名 `kemall_spu`，由 `data-sync-service` 异步同步。

- 服务：`search-service`（直连端口 `8085`）
- 网关前缀：`/api/search`，`StripPrefix=2`
- 鉴权：匿名访问，网关白名单 `/api/search/**`
- 关联文档：[消费者商品接口](../product/product-consumer-api.md) · [数据同步服务](../sync/data-sync-service.md)

## 1. 统一约定

### 1.1 响应结构

所有接口返回 `common-contract` 的 `Result<T>`：

```json
{
  "code": 200,
  "msg": "success",
  "data": {}
}
```

分页数据使用 `PageResult<T>`：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| records | object[] | 当前页数据 |
| total | long | 命中总数 |
| page | long | 当前页码 |
| size | long | 每页条数 |

### 1.2 路径映射

| 访问方式 | 示例 |
| --- | --- |
| 经网关 | `GET http://<gateway>:8081/api/search/v1/search/products?tenantId=1&shopId=1` |
| 直连服务 | `GET http://<search-service>:8085/v1/search/products?tenantId=1&shopId=1` |

### 1.3 查询范围

所有查询都会强制附加以下过滤条件：

- `status = 1`（仅上架商品）
- `tenantId = 请求值`
- `shopId = 请求值`

因此 `tenantId`、`shopId` 均为必填参数。

## 2. 商品搜索

```http
GET /v1/search/products
```

### 2.1 查询参数

| 参数 | 类型 | 必填 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| tenantId | long | 是 | - | 租户 ID |
| shopId | long | 是 | - | 店铺 ID |
| keyword | string | 否 | - | 关键词，匹配 `spuName^3`、`subtitle`、`brandName` |
| categoryId | long | 否 | - | 分类 ID，命中 `categoryIds` 数组 |
| brandId | long | 否 | - | 品牌 ID |
| minPrice | long | 否 | - | 最低价（分），按 SKU 最低销售价过滤 |
| maxPrice | long | 否 | - | 最高价（分），按 SKU 最低销售价过滤 |
| sortBy | string | 否 | `relevance` | 排序字段：`relevance` / `price` / `publishedAt` |
| sortDir | string | 否 | `desc` | 排序方向：`asc` / `desc`；`relevance` 时忽略 |
| page | int | 否 | 1 | 页码，小于 1 按 1 处理 |
| size | int | 否 | 20 | 每页条数，最大 200 |

排序说明：

- `relevance`：按相关度 `_score` 倒序（未显式指定排序）。
- `price`：按 `minPrice` 升序/降序。
- `publishedAt`：按上架时间升序/降序。

### 2.2 响应字段（SearchProductItem）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| spuId | long | SPU ID |
| spuName | string | 商品名称 |
| subtitle | string | 副标题 |
| brandId | long | 品牌 ID |
| brandName | string | 品牌名称 |
| mainImage | string | 主图 URL |
| minPrice | long | 最低价（分） |
| maxPrice | long | 最高价（分） |
| skuCount | int | 启用 SKU 数 |
| categoryIds | long[] | 分类 ID 列表 |
| publishedAt | string | 上架时间，ISO-8601（`yyyy-MM-dd'T'HH:mm:ss`） |

> 搜索结果只用于列表展示；详情、SKU 与分类树请调用 [消费者商品接口](../product/product-consumer-api.md)，以保证强一致。

### 2.3 响应示例

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "records": [
      {
        "spuId": 8605,
        "spuName": "测试商品 8605",
        "subtitle": "副标题",
        "brandId": 1,
        "brandName": "测试品牌",
        "mainImage": "https://cdn.example.com/1.jpg",
        "minPrice": 9900,
        "maxPrice": 12900,
        "skuCount": 2,
        "categoryIds": [101, 201],
        "publishedAt": "2026-12-01T10:00:00"
      }
    ],
    "total": 1,
    "page": 1,
    "size": 20
  }
}
```

### 2.4 请求示例

```http
GET /v1/search/products?tenantId=1&shopId=1&keyword=纯棉&categoryId=101&minPrice=5000&maxPrice=20000&sortBy=price&sortDir=asc&page=1&size=20
```

## 3. 搜索补全

```http
GET /v1/search/suggest
```

基于 completion suggester，索引字段为 `suggest`，上下文为 `shopId` / `tenantId` / `categoryId`。

### 3.1 查询参数

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| prefix | string | 是 | 补全前缀，不能为空 |
| shopId | long | 是 | 店铺上下文，必填 |
| tenantId | long | 否 | 租户上下文；传入时参与过滤 |

固定返回最多 10 条，自动去重。

### 3.2 响应字段（SuggestItem[]）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| text | string | 补全文本 |
| spuId | long | 关联 SPU ID |

### 3.3 响应示例

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    {"text": "测试商品 8605", "spuId": 8605},
    {"text": "测试品牌", "spuId": 8605}
  ]
}
```

## 4. 错误码

| HTTP | code | 说明 |
| --- | --- | --- |
| 400 | 40000 | 参数校验失败：缺少 `tenantId`/`shopId`/`prefix`、`minPrice > maxPrice`、不支持的 `sortBy` 等 |
| 500 | 50000 | 系统繁忙（如 ES 不可用） |

错误响应示例：

```json
{
  "code": 40000,
  "msg": "参数校验失败",
  "data": null
}
```

## 5. 索引与同步说明

- 读写别名：`kemall_spu`；物理索引：`kemall_spu_v1`（可滚动升级）。
- 文档粒度为单个 SPU，包含搜索结果与补全所需字段。
- 数据由 `data-sync-service` 消费 Canal Kafka 消息后写入，使用 `version_type=external_gte` 保证乱序消息不会覆盖新版本；详见 [数据同步服务说明](../sync/data-sync-service.md)。
- 商品删除或软删除时写入 `status=-1` 的墓碑文档，由搜索侧的 `status=1` 过滤屏蔽。
