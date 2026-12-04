package com.kemall.cart.api.dto.cartquery;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 当前用户购物车汇总。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartSummaryInfo {

    /** 非空购物车数量 */
    private Integer cartCount;

    /** 商品种类总数 */
    private Integer itemCount;

    /** 商品总数量 */
    private Integer totalQuantity;

    /** 选中种类总数（含失效） */
    private Integer selectedCount;

    /** 选中总数量（含失效） */
    private Integer selectedQuantity;
}
