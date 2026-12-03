package com.kemall.product.api.dto.consumer;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 消费者商品详情（含富文本详情）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConsumerSpuDetailInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long spuId;

    private String spuCode;

    private String spuName;

    private String subtitle;

    private Long brandId;

    private String brandName;

    private String mainImage;

    private List<String> images;

    private String description;

    /** 富文本详情（HTML/JSON） */
    private String detailContent;

    private List<Long> categoryIds;

    private List<ConsumerAttributeInfo> attributes;

    private List<ConsumerSpecGroup> specs;

    private Long minPrice;

    private Long maxPrice;

    private Integer skuCount;

    private LocalDateTime publishedAt;
}
