package com.kemall.cart.api.dto.cartquery;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 店铺购物车详情（读模型）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartDetailInfo {

    private Long cartId;

    private String cartNo;

    private Long tenantId;

    private Long shopId;

    private String currency;

    /** 1 正常，2 停用 */
    private Integer status;

    /** 商品种类数 */
    private Integer itemCount;

    /** 商品总数量 */
    private Integer totalQuantity;

    /** 选中种类数（含失效） */
    private Integer selectedCount;

    /** 选中总数量（含失效） */
    private Integer selectedQuantity;

    /** 选中且有效商品金额，最小货币单位 */
    private Long selectedAmount;

    /** 有效商品 */
    private List<CartItemDetailInfo> validItems;

    /** 失效商品 */
    private List<CartItemDetailInfo> invalidItems;

    private LocalDateTime updatedAt;
}
