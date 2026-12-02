package com.kemall.product.spu.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 商品 SPU（product_spu）。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductSpu {

    /** 草稿 */
    public static final int STATUS_DRAFT = 0;

    /** 上架 */
    public static final int STATUS_ON_SHELF = 1;

    /** 下架 */
    public static final int STATUS_OFF_SHELF = 2;

    private Long id;

    private Long tenantId;

    private Long shopId;

    private String spuCode;

    private String spuName;

    private String subtitle;

    private Long brandId;

    private String mainImage;

    private String description;

    private String detailContent;

    private Integer productStatus;

    private Integer version;

    private LocalDateTime publishedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public boolean isOnShelf() {
        return productStatus != null && productStatus == STATUS_ON_SHELF;
    }
}
