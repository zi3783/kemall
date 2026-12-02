package com.kemall.product.api.dto.query;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 平台后台 SPU 详情（含富文本描述与详情内容）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlatformSpuDetailInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long tenantId;

    private Long shopId;

    private String spuCode;

    private String spuName;

    private String subtitle;

    private Long brandId;

    private String mainImage;

    /** 商品描述（富文本）。 */
    private String description;

    /** 商品详情内容（富文本）。 */
    private String detailContent;

    /** 0=草稿，1=上架，2=下架 */
    private Integer productStatus;

    private Integer version;

    private LocalDateTime publishedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
