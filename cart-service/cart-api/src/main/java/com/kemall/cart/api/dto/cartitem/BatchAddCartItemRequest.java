package com.kemall.cart.api.dto.cartitem;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 批量加购请求。单次 items ≤ 50。
 */
@Data
public class BatchAddCartItemRequest {

    @NotEmpty(message = "加购条目不能为空")
    @Size(max = 50, message = "单次批量加购不能超过 50 条")
    @Valid
    private List<AddCartItemRequest> items;
}
