package com.kemall.cart.api.dto.cartitem;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 购物车明细更新请求（PATCH 风格：null 表示不改）。
 */
@Data
public class UpdateCartItemRequest {

    @Min(value = 1, message = "数量必须大于 0")
    @Max(value = 9999, message = "数量不能超过 9999")
    private Integer quantity;

    /** 是否选中；null 表示不改 */
    private Boolean selected;
}
