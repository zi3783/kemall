package com.kemall.datasync.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * 商品搜索文档（kemall_spu）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SpuSearchDocument {

    private Long spuId;

    private Long tenantId;

    private Long shopId;

    private String spuCode;

    private String spuName;

    private String subtitle;

    private Long brandId;

    private String brandName;

    private List<Long> categoryIds;

    private String mainImage;

    private List<String> images;

    private Long minPrice;

    private Long maxPrice;

    private Integer skuCount;

    /** 与 product_spu.product_status 一致；-1 表示已删除（墓碑文档） */
    private Integer status;

    /** ISO-8601 字符串，ES date 字段可直接解析 */
    private String publishedAt;

    private List<AttributeDoc> attributes;

    private List<SpecDoc> specs;

    /** 同步版本，对账使用 */
    private Long syncVersion;

    /** completion suggester 载荷 */
    private Map<String, Object> suggest;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AttributeDoc {

        private Long attributeId;

        private String attributeName;

        private String valueText;

        private String valueKeyword;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SpecDoc {

        private Long specId;

        private String specName;

        private Long valueId;

        private String valueName;
    }
}
