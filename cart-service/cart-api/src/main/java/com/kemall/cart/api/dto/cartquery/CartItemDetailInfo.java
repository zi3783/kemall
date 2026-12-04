package com.kemall.cart.api.dto.cartquery;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 购物车商品明细（含展示快照）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartItemDetailInfo {

    private Long itemId;

    private Long spuId;

    private Long skuId;

    private String productName;

    private String skuName;

    /** SKU 规格 JSON 原文 */
    private String specJson;

    private String mainImage;

    private Integer quantity;

    private Boolean selected;

    /** 1 有效，2 SPU 下架，3 SKU 禁用，4 商品不可售，5 待校验 */
    private Integer validStatus;

    private String invalidReason;

    /** 价格快照，最小货币单位 */
    private Long priceSnapshot;

    private String currency;

    private LocalDateTime priceSnapshotAt;

    /** 小计 = priceSnapshot × quantity */
    private Long subtotal;

    private LocalDateTime createdAt;
}
