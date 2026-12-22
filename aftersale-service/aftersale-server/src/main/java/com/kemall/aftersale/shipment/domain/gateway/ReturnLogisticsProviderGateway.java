package com.kemall.aftersale.shipment.domain.gateway;

/**
 * 退货物流服务商网关端口（V1 仅回调验签）。
 */
public interface ReturnLogisticsProviderGateway {

    /**
     * 校验回调签名：{@code X-Logistics-Signature = hex(HMAC-SHA256(rawBody, secret))}。
     * 验签失败抛 LOGISTICS_SIGNATURE_INVALID。
     */
    void verifyCallback(String rawBody, String signature);
}
