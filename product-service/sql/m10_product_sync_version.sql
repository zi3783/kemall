-- =============================================================================
-- M10：商品同步版本表（ES 同步的唯一事件源）
-- =============================================================================
-- 说明：
--   1. 所有商品写操作（SPU/SKU/媒体/属性值/规格/分类关联）在业务事务内对
--      product_sync_version 做一次 bump（INSERT ... ON DUPLICATE KEY UPDATE version = version + 1）。
--   2. data-sync-service 只监听本表的 binlog，经 Canal → Kafka 获取 spu_id，
--      再回查 product_db 组装完整 ES 文档，写入时使用 version + external_gte 保证幂等有序。
--   3. 字典（品牌/分类/属性）变更由写侧反查受影响 spu_id 后批量 bump。
-- =============================================================================

USE product_db;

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
