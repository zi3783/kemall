package com.kemall.cart.api.dto.cartitem;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 加购请求（单条）。
 */
@Data
public class AddCartItemRequest {

    @NotNull(message = "SPU ID 不能为空")
    private Long spuId;

    @NotNull(message = "SKU ID 不能为空")
    private Long skuId;

    @NotNull(message = "数量不能为空")
    @Min(value = 1, message = "数量必须大于 0")
    @Max(value = 9999, message = "数量不能超过 9999")
    private Integer quantity;
}
