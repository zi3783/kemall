package com.kemall.trace.order.domain.gateway;

import com.kemall.pay.api.rpc.dto.PaymentRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcRequest;

/**
 * 支付服务网关（domain 端口，infra 层 Dubbo 实现）。
 *
 * <p>下单创建支付单不走本网关（由 Outbox 投递 {@code ORDER_PAYMENT_CREATE}），
 * 本网关只承载取消/退款流程中的同步调用：关闭支付单、查询支付单（结果未知时同身份重放）、
 * 发起退款。</p>
 */
public interface PayGateway {

    /**
     * 关闭支付单（幂等）：用于未支付取消/超时关闭。
     *
     * @param reasonType 1超时关闭 2用户取消 3商家取消 4平台取消
     */
    PaymentRpcInfo closePayment(String idempotencyKey, String paymentNo, Integer reasonType);

    /**
     * 按支付单号查询（RPC 结果未知时确认实际状态）。
     */
    PaymentRpcInfo queryPayment(String paymentNo);

    /**
     * 发起退款（幂等）。
     */
    RefundRpcInfo refund(String idempotencyKey, RefundRpcRequest request);
}
