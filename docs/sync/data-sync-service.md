# 数据同步服务说明（data-sync-service）

商品数据的异步同步服务：监听 Canal 投递到 Kafka 的 `product_sync_version` 变更消息，回查 `product_db` 组装完整文档，写入 Elasticsearch。

- 服务：`data-sync-service`（端口 `8084`）
- **不对外提供 HTTP 接口**，仅作为 Kafka 消费者与 ES 写入方运行
- 不注册网关路由
- 关联文档：[搜索服务接口](../search/search-api.md) · [消费者商品接口](../product/product-consumer-api.md)

## 1. 链路总览

```text
product_db 业务写事务
  ├─ 业务表写入（product_spu / product_sku / ...）
  └─ product_sync_version 版本 +1（同一事务）
            │ binlog
            ▼
         Canal Server
            │ Kafka Producer
            ▼
  Kafka topic: product_sync_version
            │
            ▼
    data-sync-service
      1. 读取 product_sync_version.version → M
      2. 回查 product_db 组装 SpuSearchDocument
      3. 写入 ES 别名 kemall_spu（_id=spuId, version=M, external_gte）
            │
            ▼
  Elasticsearch 物理索引 kemall_spu_v1
```

同步事件源只有一张表：`product_sync_version`。SPU、SKU、媒体、属性值、规格、分类关联等写操作都会在同一业务事务内对其 bump；品牌/分类/属性字典变更由写侧反查受影响 SPU 后批量 bump。

## 2. Kafka 消息契约

### 2.1 Topic 与消费组

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `kemall.sync.topic` | `product_sync_version` | Canal 投递的同步事件 Topic |
| `kemall.sync.consumer-group` | `data-sync-service` | 消费组 |
| `kemall.sync.dead-letter-topic` | `product_sync_version.DLT` | 重试耗尽后的死信 Topic |
| `spring.kafka.bootstrap-servers` | `${ke.addr}:9092` | Kafka 地址 |
| `spring.kafka.listener.concurrency` | `1` | 单线程串行消费 |
| `spring.kafka.consumer.max-poll-records` | `1` | 单次拉取一条，降低并发写压力 |

### 2.2 消息体

消息为 Canal 标准 JSON，关键字段：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `database` | string | 库名，应包含 `product_db` |
| `table` | string | 表名，必须为 `product_sync_version` |
| `type` | string | `INSERT` / `UPDATE` / `DELETE` |
| `isDdl` | boolean | DDL 消息会被直接忽略 |
| `data` | object[] | 变更后数据；DELETE 时通常为旧行 |
| `old` | object[] | 变更前数据 |
| `ts` | long | 时间戳 |

服务从 `data` 与 `old` 中提取 `spu_id`（兼容 `spuId`），同一消息内去重后逐个同步。

### 2.3 消息示例

```json
{
  "database": "product_db",
  "table": "product_sync_version",
  "type": "UPDATE",
  "isDdl": false,
  "data": [
    {
      "spu_id": "8605",
      "tenant_id": "1",
      "shop_id": "1",
      "version": "12",
      "updated_at": "2026-12-03 10:00:00.123"
    }
  ],
  "old": [
    {
      "spu_id": "8605",
      "version": "11"
    }
  ],
  "ts": 1796301600000
}
```

> Kafka 消息的 value 以 UTF-8 JSON 字符串消费（`StringDeserializer`），不做额外反序列化配置。

### 2.4 失败与死信

- 消费失败时抛出异常，由 `DefaultErrorHandler` 本地重试：首次 + 重试 2 次，最多 3 次。
- 仍失败则投递到 `product_sync_version.DLT`，不会无限重试。
- `ack-mode=record`，每条消息处理完成后提交位点。
- 死信 Topic 需提前创建或允许 Broker 自动创建；建议配置保留策略并接入告警。

## 3. 同步处理逻辑

1. **读取版本**：事务内执行 `SELECT version, tenant_id, shop_id FROM product_sync_version WHERE spu_id = ?`。
2. **组装文档**：
   - `product_spu` 基础信息（名称、副标题、品牌、主图、状态、上架时间）。
   - `product_spu_category` → `categoryIds`。
   - `product_media` 中主图/轮播图。
   - `product_sku` 启用 SKU 的价格聚合（最低价、最高价、数量）。
   - `product_spu_attribute_value` + `product_attribute` → 属性 nested 文档。
   - `product_specification` + `product_specification_value` → 规格 nested 文档。
   - `product_brand` → 品牌名称。
3. **写入 ES**：
   - 索引：别名 `kemall_spu`。
   - `_id = spuId`，`version = syncVersion`，`version_type = external_gte`。
   - 旧消息（版本较小）不会覆盖新文档，天然幂等。
4. **删除语义**：SPU 已删除/软删除时写 `status = -1` 的墓碑文档，不物理删除，避免 ES tombstone 导致旧版本复活。
5. **未上架语义**：SPU 存在但处于草稿/下架状态时正常写入，`status` 取业务状态值；搜索侧强制 `status=1` 过滤。

## 4. Elasticsearch 索引

### 4.1 索引与别名

| 项 | 值 |
| --- | --- |
| 物理索引 | `kemall_spu_v1` |
| 读写别名 | `kemall_spu` |
| 分片 / 副本 | 1 / 0（开发默认） |
| 文档粒度 | 一个 SPU 一篇文档 |

服务启动时若索引/别名不存在会自动创建。

### 4.2 字段映射

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `spuId` | long | SPU ID |
| `tenantId` | long | 租户，强制过滤 |
| `shopId` | long | 店铺，强制过滤 |
| `spuCode` | keyword | SPU 编码 |
| `spuName` | text（ik_max_word / ik_smart）+ `keyword` 子字段 | 商品名称 |
| `subtitle` | text（ik） | 副标题 |
| `brandId` | long | 品牌 ID |
| `brandName` | keyword | 品牌名称 |
| `categoryIds` | long[] | 分类 ID |
| `mainImage` | keyword，index=false | 主图 |
| `images` | keyword，index=false | 图片列表 |
| `minPrice` / `maxPrice` | long | 启用 SKU 价格区间（分） |
| `skuCount` | integer | 启用 SKU 数 |
| `status` | integer | 业务状态；`-1` 为墓碑 |
| `publishedAt` | date | 上架时间（ISO-8601 字符串） |
| `attributes` | nested | `attributeId` / `attributeName` / `valueText` / `valueKeyword` |
| `specs` | nested | `specId` / `specName` / `valueId` / `valueName` |
| `syncVersion` | long | 同步版本，仅供对账，不对外返回 |
| `suggest` | completion | 补全字段，上下文 `shopId` / `tenantId` / `categoryId` |

说明：

- 不存储成本价，也不存储商品富文本详情；详情由 product-service 直接读库返回。
- `suggest.input` 使用商品名称与品牌名称，由索引期 IK 分词处理。

### 4.3 文档示例

```json
{
  "spuId": 8605,
  "tenantId": 1,
  "shopId": 1,
  "spuCode": "SPU-TEST-8605",
  "spuName": "测试商品 8605",
  "subtitle": "副标题",
  "brandId": 1,
  "brandName": "测试品牌",
  "categoryIds": [101, 201],
  "mainImage": "https://cdn.example.com/1.jpg",
  "images": ["https://cdn.example.com/1.jpg", "https://cdn.example.com/2.jpg"],
  "minPrice": 9900,
  "maxPrice": 12900,
  "skuCount": 2,
  "status": 1,
  "publishedAt": "2026-12-01T10:00:00",
  "attributes": [
    {
      "attributeId": 11,
      "attributeName": "材质",
      "valueText": "纯棉",
      "valueKeyword": "纯棉"
    }
  ],
  "specs": [
    {
      "specId": 21,
      "specName": "颜色",
      "valueId": 31,
      "valueName": "红色"
    }
  ],
  "syncVersion": 12,
  "suggest": {
    "input": ["测试商品 8605", "测试品牌"],
    "contexts": {
      "shopId": ["1"],
      "tenantId": ["1"],
      "categoryId": ["101", "201"]
    }
  }
}
```

## 5. 对账与全量重建

### 5.1 每日对账

`ReconcileJob` 默认每天 `03:30` 执行：

1. 按 `spu_id` 游标分页读取 `product_sync_version`，每批 1000。
2. 使用 ES `mget`（经别名）批量读取文档的 `syncVersion`。
3. 文档缺失或版本不一致时，逐条重新同步。
4. 统计不一致率；超过 1% 输出 ERROR 日志告警，**不自动触发重建**。

定时表达式可通过 `kemall.sync.reconcile.cron` 调整。

### 5.2 全量重建（手动开关）

默认关闭。设置 `kemall.sync.full-sync.enabled=true` 后，服务启动时执行：

1. 读取别名当前指向的物理索引，计算目标版本 `v{N+1}`。
2. 创建新索引（复用同一 mapping）。
3. 分页读取全部 `product_sync_version`，逐条组装并 bulk 写入新索引。
4. 原子切换别名到新索引。
5. 删除旧索引。

重建完成后应关闭该开关，避免每次启动重复重建。

## 6. 数据库表

同步事件源表 `product_sync_version` 的 DDL：

```sql
CREATE TABLE IF NOT EXISTS product_sync_version
(
    spu_id     BIGINT      NOT NULL COMMENT 'SPU ID',
    tenant_id  BIGINT      NOT NULL COMMENT 'SPU 所属租户',
    shop_id    BIGINT      NOT NULL COMMENT 'SPU 所属店铺',
    version    BIGINT      NOT NULL DEFAULT 1 COMMENT '同步版本号，每次写操作 +1',
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (spu_id),
    KEY idx_sync_version_scope (tenant_id, shop_id),
    KEY idx_sync_version_updated (updated_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='商品同步版本（ES 同步事件源）';
```

Canal 侧需将监听范围限定为 `product_db.product_sync_version`，并以 Kafka 模式投递到 `product_sync_version` Topic。

## 7. 核心配置

```yaml
spring:
  kafka:
    bootstrap-servers: ${ke.addr:127.0.0.1}:9092
    consumer:
      group-id: data-sync-service
      auto-offset-reset: earliest
      enable-auto-commit: false
      key-deserializer: org.apache.kafka.common.serialization.StringDeserializer
      value-deserializer: org.apache.kafka.common.serialization.StringDeserializer
      max-poll-records: 1
    producer:
      key-serializer: org.apache.kafka.common.serialization.StringSerializer
      value-serializer: org.apache.kafka.common.serialization.StringSerializer
    listener:
      concurrency: 1
      ack-mode: record

kemall:
  elasticsearch:
    uris:
      - http://${ke.addr:127.0.0.1}:9200
    index: kemall_spu_v1
    alias: kemall_spu
  sync:
    topic: product_sync_version
    consumer-group: data-sync-service
    dead-letter-topic: product_sync_version.DLT
    reconcile:
      cron: "0 30 3 * * *"
    full-sync:
      enabled: false
```

| 配置 | 说明 |
| --- | --- |
| `spring.kafka.*` | Kafka 连接、序列化、消费组、位点与并发 |
| `kemall.elasticsearch.uris` | ES 地址，必填 |
| `kemall.elasticsearch.index/alias` | 物理索引与读写别名 |
| `kemall.sync.topic` | 同步事件 Topic |
| `kemall.sync.consumer-group` | 消费组 |
| `kemall.sync.dead-letter-topic` | 死信 Topic |
| `kemall.sync.reconcile.cron` | 对账定时表达式 |
| `kemall.sync.full-sync.enabled` | 全量重建开关，默认 `false` |

## 8. 运维注意

- 生产环境需保证 ES 已安装 IK 分词插件（本设计使用 `ik_max_word` / `ik_smart`）。
- Topic 分区数与消费并发需匹配：当前 `concurrency=1`，多分区会由单线程顺序消费，吞吐不足时可提升并发，但需接受同 SPU 的跨分区乱序（`external_gte` 已兜底）。
- 死信 Topic 需要监控与人工补偿；补偿时可手动向 `product_sync_version` bump 一次版本触发重同步。
- 别名切换期间搜索服务无需重启，读写均通过别名完成。
