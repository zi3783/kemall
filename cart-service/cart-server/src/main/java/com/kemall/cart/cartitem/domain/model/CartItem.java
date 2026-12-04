package com.kemall.cart.cartitem.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 购物车商品明细（cart_item）。
 *
 * <p>商品名称、规格、主图、价格均为展示快照；最终价格由交易服务在结算时重查商品服务。</p>
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartItem {

    /** 有效 */
    public static final int VALID_STATUS_VALID = 1;

    /** SPU 下架 */
    public static final int VALID_STATUS_SPU_OFF_SHELF = 2;

    /** SKU 禁用 */
    public static final int VALID_STATUS_SKU_DISABLED = 3;

    /** 商品不可售 */
    public static final int VALID_STATUS_UNSELLABLE = 4;

    /** 待校验 */
    public static final int VALID_STATUS_PENDING = 5;

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long cartId;

    private Long spuId;

    private Long skuId;

    /** 商品名称快照 */
    private String productName;

    /** SKU 名称快照 */
    private String skuName;

    /** SKU 规格快照（JSON 原文） */
    private String skuSpecJson;

    /** 商品主图快照 */
    private String mainImage;

    private Integer quantity;

    private Boolean selected;

    private Integer validStatus;

    private String invalidReason;

    /** 价格快照，最小货币单位 */
    private Long priceSnapshot;

    private String currency;

    private LocalDateTime priceSnapshotAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
