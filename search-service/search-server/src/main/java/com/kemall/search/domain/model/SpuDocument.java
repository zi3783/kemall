package com.kemall.search.domain.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;

/**
 * ES 搜索文档反序列化映射（仅包含列表展示需要的字段）。
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class SpuDocument {

    private Long spuId;

    private String spuName;

    private String subtitle;

    private Long brandId;

    private String brandName;

    private String mainImage;

    private Long minPrice;

    private Long maxPrice;

    private Integer skuCount;

    private List<Long> categoryIds;

    private String publishedAt;
}
