package com.kemall.cart.cartquery.infrastructure.persistence.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 购物车读模型视图：cart 与 cart_item 的扁平投影。
 */
@Data
public class CartItemViewPO {

    private Long cartId;

    private String cartNo;

    private Long tenantId;

    private Long shopId;

    private String currency;

    private Integer cartStatus;

    private LocalDateTime cartUpdatedAt;

    private Long itemId;

    private Long spuId;

    private Long skuId;

    private String productName;

    private String skuName;

    private String skuSpecJson;

    private String mainImage;

    private Integer quantity;

    private Integer selected;

    private Integer validStatus;

    private String invalidReason;

    private Long priceSnapshot;

    private String itemCurrency;

    private LocalDateTime priceSnapshotAt;

    private LocalDateTime itemCreatedAt;
}
