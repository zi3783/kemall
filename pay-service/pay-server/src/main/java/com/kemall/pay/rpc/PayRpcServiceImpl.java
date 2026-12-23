package com.kemall.pay.rpc;

import com.kemall.pay.api.rpc.PayRpcService;
import com.kemall.pay.api.rpc.dto.CreatePaymentRpcRequest;
import com.kemall.pay.api.rpc.dto.ExecutePaymentRpcRequest;
import com.kemall.pay.api.rpc.dto.PayCloseRpcResult;
import com.kemall.pay.api.rpc.dto.PaymentAttemptRpcInfo;
import com.kemall.pay.api.rpc.dto.PaymentRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcRequest;
import com.kemall.pay.payment.application.service.PaymentAppService;
import com.kemall.pay.payment.application.service.PaymentExecuteAppService;
import com.kemall.pay.payment.application.service.PayRefundAppService;
import com.kemall.pay.payment.domain.exception.PayBusinessException;
import com.kemall.pay.payment.domain.exception.PayErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.Map;

/**
 * 支付服务 RPC Provider。
 *
 * <p>创建/关单/查询/执行/重新支付/退款均已实现；执行与退款在本阶段由桩支付通道驱动（STUB），
 * 按 {@code pay.provider.stub.outcome} 返回 SUCCESS/FAILED/UNKNOWN。</p>
 */
@Slf4j
@DubboService
@RequiredArgsConstructor
public class PayRpcServiceImpl implements PayRpcService {

    private final PaymentAppService paymentAppService;
    private final PaymentExecuteAppService paymentExecuteAppService;
    private final PayRefundAppService payRefundAppService;

    @Override
    public PaymentRpcInfo createPayment(String idempotencyKey, CreatePaymentRpcRequest request) {
        return paymentAppService.createPayment(idempotencyKey, request);
    }

    @Override
    public PaymentRpcInfo queryPayment(String paymentNo) {
        return paymentAppService.queryPayment(paymentNo);
    }

    @Override
    public PaymentRpcInfo closePayment(String idempotencyKey, String paymentNo, Integer reasonType) {
        return paymentAppService.closePayment(idempotencyKey, paymentNo, reasonType);
    }

    @Override
    public PayCloseRpcResult closePaymentByOrder(Long tenantId, Long orderId, String orderNo,
                                                 Integer reasonType) {
        if (tenantId == null || orderId == null) {
            throw new PayBusinessException(PayErrorCode.PAY_ORDER_REQUIRED,
                    Map.of("rule", "tenantId/orderId required"));
        }
        return paymentAppService.closePaymentByOrder(tenantId, orderId, orderNo, reasonType);
    }

    @Override
    public RefundRpcInfo refund(String idempotencyKey, RefundRpcRequest request) {
        return payRefundAppService.refund(idempotencyKey, request);
    }

    @Override
    public PaymentAttemptRpcInfo executePayment(String idempotencyKey, ExecutePaymentRpcRequest request) {
        return paymentExecuteAppService.executePayment(idempotencyKey, request);
    }

    @Override
    public PaymentAttemptRpcInfo repayPayment(String idempotencyKey, String paymentNo, String providerType,
                                              String paymentMethod) {
        return paymentExecuteAppService.repayPayment(idempotencyKey, paymentNo, providerType, paymentMethod);
    }
}
