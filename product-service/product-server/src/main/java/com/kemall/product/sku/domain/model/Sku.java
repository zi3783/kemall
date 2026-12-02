package com.kemall.product.sku.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 商品 SKU（product_sku）。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Sku {

    /** 启用 */
    public static final int STATUS_ENABLED = 1;

    /** 禁用 */
    public static final int STATUS_DISABLED = 0;

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long spuId;

    private String skuCode;

    private String skuName;

    private String barcode;

    /** 规范化规格 JSON 字符串 */
    private String specJson;

    private String specHash;

    private Long salePrice;

    private Long marketPrice;

    private Long costPrice;

    private String currency;

    private Integer weightGram;

    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
