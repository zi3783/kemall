package com.kemall.product.api.dto.media;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 商品媒体信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MediaInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long spuId;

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
