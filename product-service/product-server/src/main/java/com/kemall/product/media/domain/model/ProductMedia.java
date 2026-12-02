package com.kemall.product.media.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 商品媒体（product_media）。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductMedia {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long spuId;

    /** 仅 mediaUsage=4 时有值 */
    private Long skuId;

    /** 1=图片，2=视频 */
    private Integer mediaType;

    /** 1=主图，2=轮播图，3=详情，4=SKU 媒体 */
    private Integer mediaUsage;

    private String mediaUrl;

    private String thumbnailUrl;

    private Integer sortNo;

    private LocalDateTime createdAt;
}
