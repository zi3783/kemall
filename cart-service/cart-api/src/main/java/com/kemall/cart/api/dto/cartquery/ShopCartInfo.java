package com.kemall.cart.api.dto.cartquery;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 跨店铺购物车列表项（按店铺分组后的一辆购物车）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShopCartInfo {

    private Long cartId;

    private String cartNo;

    private Long tenantId;

    private Long shopId;

    private String currency;

    private Integer status;

    private Integer itemCount;

    private Integer totalQuantity;

    private Integer selectedCount;

    private Integer selectedQuantity;

    /** 选中且有效商品金额，最小货币单位 */
    private Long selectedAmount;

    private LocalDateTime updatedAt;
}
