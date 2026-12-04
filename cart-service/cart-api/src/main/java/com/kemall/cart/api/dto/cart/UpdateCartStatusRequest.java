package com.kemall.cart.api.dto.cart;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 购物车状态变更请求。
 */
@Data
public class UpdateCartStatusRequest {

    @NotNull(message = "租户 ID 不能为空")
    private Long tenantId;

    @NotNull(message = "店铺 ID 不能为空")
    private Long shopId;

    /** ISO 4217 币种，缺省 CNY */
    private String currency;

    /** 1 正常，2 停用 */
    @NotNull(message = "状态不能为空")
    @Min(value = 1, message = "状态只能为 1 或 2")
    @Max(value = 2, message = "状态只能为 1 或 2")
    private Integer status;
}
