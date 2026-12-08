# 消费者商品接口文档（product-service）

面向 C 端商品详情页的只读接口。数据直接读取 MySQL（强一致），仅返回**上架状态**的商品。

- 服务：`product-service`（直连端口 `8083`）
- 网关前缀：`/api/product`，`StripPrefix=2`
- 鉴权：匿名访问，网关与服务端均已加入白名单（`/api/product/v1/products/**`、`/v1/products/**`）
- 关联文档：[商品内部 RPC 契约](./product-rpc-api.md) · [搜索服务接口](../search/search-api.md) · [数据同步服务](../sync/data-sync-service.md)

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

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| code | int | 200 成功；其他为业务/系统错误码 |
| msg | string | 提示信息 |
| data | object | 业务数据，失败时可能为空 |

### 1.2 路径映射

| 访问方式 | 示例 |
| --- | --- |
| 经网关 | `GET http://<gateway>:8081/api/product/v1/products/8605` |
| 直连服务 | `GET http://<product-service>:8083/v1/products/8605` |

### 1.3 时间格式

详情中的时间字段（如 `publishedAt`）由 `common-web` 统一序列化为 `yyyy-MM-dd HH:mm:ss`。

## 2. 商品详情

```http
GET /v1/products/{spuId}
```

### 2.1 路径参数

| 参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| spuId | long | 是 | SPU ID |

### 2.2 响应字段（ConsumerSpuDetailInfo）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| spuId | long | SPU ID |
| spuCode | string | SPU 编码 |
| spuName | string | 商品名称 |
| subtitle | string | 副标题 |
| brandId | long | 品牌 ID，可为空 |
| brandName | string | 品牌名称；品牌不可用时为空 |
| mainImage | string | 主图 URL |
| images | string[] | 主图 + 轮播图 URL（去重） |
| description | string | 商品简介 |
| detailContent | string | 富文本详情（HTML/JSON 原文） |
| categoryIds | long[] | 关联分类 ID（平台 + 店铺） |
| attributes | object[] | 商品属性，见下表 |
| specs | object[] | 规格分组，见下表 |
| minPrice | long | 启用 SKU 最低销售价（单位：分） |
| maxPrice | long | 启用 SKU 最高销售价（单位：分） |
| skuCount | int | 启用 SKU 数量 |
| publishedAt | string | 上架时间，可为空 |

**attributes[]（ConsumerAttributeInfo）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| attributeId | long | 属性 ID |
| attributeName | string | 属性名称 |
| value | any | 反序列化后的属性值（字符串/数字/布尔/数组） |

**specs[]（ConsumerSpecGroup）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| specId | long | 规格 ID |
| specName | string | 规格名称 |
| values | object[] | 规格值列表：`valueId`、`valueName` |

### 2.3 响应示例

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "spuId": 8605,
    "spuCode": "SPU-TEST-8605",
    "spuName": "测试商品 8605",
    "subtitle": "副标题",
    "brandId": 1,
    "brandName": "测试品牌",
    "mainImage": "https://cdn.example.com/1.jpg",
    "images": [
      "https://cdn.example.com/1.jpg",
      "https://cdn.example.com/2.jpg"
    ],
    "description": "商品简介",
    "detailContent": "<p>富文本详情</p>",
    "categoryIds": [101, 201],
    "attributes": [
      {"attributeId": 11, "attributeName": "材质", "value": "纯棉"}
    ],
    "specs": [
      {
        "specId": 21,
        "specName": "颜色",
        "values": [
          {"valueId": 31, "valueName": "红色"},
          {"valueId": 32, "valueName": "蓝色"}
        ]
      }
    ],
    "minPrice": 9900,
    "maxPrice": 12900,
    "skuCount": 2,
    "publishedAt": "2026-12-01 10:00:00"
  }
}
```

## 3. 商品 SKU 列表

```http
GET /v1/products/{spuId}/skus
```

仅返回**启用状态（status=1）**的 SKU，不含成本价等敏感字段。

### 3.1 响应字段（ConsumerSkuInfo[]）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | long | SKU ID |
| skuCode | string | SKU 编码 |
| skuName | string | SKU 名称 |
| salePrice | long | 销售价（分） |
| marketPrice | long | 市场价（分） |
| currency | string | 币种 |
| weightGram | int | 重量（克） |
| status | int | SKU 状态，恒为 1 |
| specJson | object | 规格编码 → 规格值编码，如 `{"color":"red"}` |

### 3.2 响应示例

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "id": 9701,
      "skuCode": "SKU-9701",
      "skuName": "红色",
      "salePrice": 9900,
      "marketPrice": 12900,
      "currency": "CNY",
      "weightGram": 500,
      "status": 1,
      "specJson": {"color": "red"}
    }
  ]
}
```

## 4. 平台分类树

```http
GET /v1/products/categories/tree
```

仅返回**平台分类（categoryType=1）且启用**的节点，按 `sortNo` 组织父子层级。

### 4.1 响应字段（ConsumerCategoryTreeInfo[]）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | long | 分类 ID |
| parentId | long | 父分类 ID，根节点为 0 |
| categoryCode | string | 分类编码 |
| categoryName | string | 分类名称 |
| level | int | 层级 |
| icon | string | 图标 URL |
| sortNo | int | 排序值 |
| children | object[] | 子分类，结构相同 |

### 4.2 响应示例

```json
{
  "code": 200,
  "msg": "success",
  "data": [
    {
      "id": 100,
      "parentId": 0,
      "categoryCode": "C100",
      "categoryName": "服饰",
      "level": 1,
      "icon": "https://cdn.example.com/c100.png",
      "sortNo": 1,
      "children": [
        {
          "id": 101,
          "parentId": 100,
          "categoryCode": "C101",
          "categoryName": "男装",
          "level": 2,
          "icon": null,
          "sortNo": 1,
          "children": []
        }
      ]
    }
  ]
}
```

## 5. 错误码

| HTTP | code | 说明 |
| --- | --- | --- |
| 404 | 30401 | 商品不存在 / 未上架 / 已删除 |
| 400 | 30402 | 消费者查询参数不合法 |

错误响应示例：

```json
{
  "code": 30401,
  "msg": "商品不存在或已下架",
  "data": null
}
```

## 6. 可见性与一致性说明

- 详情、SKU、分类树全部读取业务库，不经过 ES，保证下单前的强一致。
- 商品处于草稿、下架、软删除状态时，详情与 SKU 接口统一返回 `30401`。
- 分类树只返回平台分类；店铺自定义分类不对外暴露。
