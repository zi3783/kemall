package com.kemall.cart.api.dto.cart;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 按需创建或获取购物车请求。
 */
@Data
public class CreateCartRequest {

    @NotNull(message = "租户 ID 不能为空")
    private Long tenantId;

    @NotNull(message = "店铺 ID 不能为空")
    private Long shopId;

    /** ISO 4217 币种，缺省 CNY */
    private String currency;
}
