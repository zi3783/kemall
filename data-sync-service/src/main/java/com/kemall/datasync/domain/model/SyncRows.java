package com.kemall.datasync.domain.model;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 同步源查询行（product_db 只读）。
 */
public final class SyncRows {

    private SyncRows() {
    }

    /** product_sync_version 行 */
    @Data
    public static class SyncVersion {

        private Long spuId;

        private Long tenantId;

        private Long shopId;

        private Long version;
    }

    /** product_spu 基础行 */
    @Data
    public static class SpuBasic {

        private Long spuId;

        private Long tenantId;

        private Long shopId;

        private String spuCode;

        private String spuName;

        private String subtitle;

        private Long brandId;

        private String mainImage;

        private Integer productStatus;

        private LocalDateTime publishedAt;
    }

    /** SKU 价格聚合 */
    @Data
    public static class PriceAgg {

        private Long skuCount;

        private Long minPrice;

        private Long maxPrice;
    }

    /** SPU 属性值行 */
    @Data
    public static class Attribute {

        private Long attributeId;

        private String attributeName;

        private String valueJson;
    }

    /** SPU 规格行（每个规格值一行） */
    @Data
    public static class Spec {

        private Long specId;

        private String specName;

        private Long valueId;

        private String valueName;
    }
}
