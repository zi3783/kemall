package com.kemall.pay.payment.domain.gateway;

/**
 * 支付通道执行网关端口（DDD Gateway）。
 *
 * <p>抽象实际支付通道（微信/支付宝/虚拟账户等）的「发起支付」能力。
 * 基础桩实现为 {@code StubPayProviderGateway}，按配置返回 SUCCESS/FAILED/UNKNOWN。</p>
 */
public interface PayProviderGateway {

    /**
     * 向支付通道发起执行。
     */
    ProviderExecuteResult execute(ProviderExecuteRequest request);

    /**
     * 向支付通道发起退款。
     */
    ProviderRefundResult refund(ProviderRefundRequest request);
}
