package com.kemall.cart.api.dto.cartcheckout;

import lombok.Data;

/**
 * 结算预览请求；tenantId/shopId 同时为空表示跨店铺预览。
 */
@Data
public class CheckoutPreviewRequest {

    private Long tenantId;

    private Long shopId;

    /** ISO 4217 币种；跨店铺预览时可选，用于过滤币种 */
    private String currency;
}
