package com.kemall.trace.order.domain.gateway;

import com.kemall.cart.api.dto.cartcheckout.CheckoutPreviewInfo;

/**
 * 购物车结算网关（domain 端口，infra 层 Dubbo 实现）。
 */
public interface CartCheckoutGateway {

    /**
     * 结算预览：按用户拉取按店铺分组的可结算商品（含最新价格快照）。
     *
     * @param shopId   指定店铺（独立订单场景）；null 表示跨店铺
     * @param currency 币种过滤；null 不限
     */
    CheckoutPreviewInfo preview(long userId, Long shopId, String currency);
}
