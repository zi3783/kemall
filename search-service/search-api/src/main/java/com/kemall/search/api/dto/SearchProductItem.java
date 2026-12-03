package com.kemall.search.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 消费者商品搜索结果项。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SearchProductItem implements Serializable {

    private static final long serialVersionUID = 1L;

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
