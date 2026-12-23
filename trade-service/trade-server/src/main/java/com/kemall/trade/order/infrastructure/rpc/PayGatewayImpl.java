package com.kemall.trade.order.infrastructure.rpc;

import com.kemall.pay.api.rpc.PayRpcService;
import com.kemall.pay.api.rpc.dto.ExecutePaymentRpcRequest;
import com.kemall.pay.api.rpc.dto.PayCloseRpcResult;
import com.kemall.pay.api.rpc.dto.PaymentAttemptRpcInfo;
import com.kemall.pay.api.rpc.dto.PaymentRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcRequest;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.gateway.PayGateway;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 支付服务网关 Dubbo 实现。
 *
 */
@Component
public class PayGatewayImpl implements PayGateway {

    @DubboReference(check = false, timeout = 8000, retries = 0)
    private PayRpcService payRpcService;

    @Override
    public PaymentRpcInfo closePayment(String idempotencyKey, String paymentNo, Integer reasonType) {
        try {
            return payRpcService.closePayment(idempotencyKey, paymentNo, reasonType);
        } catch (Exception e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_CLOSE_FAILED,
                    Map.of("service", "pay-service", "paymentNo", String.valueOf(paymentNo),
                            "reason", String.valueOf(e.getMessage())));
        }
    }

    @Override
    public PayCloseRpcResult closePaymentByOrder(long tenantId, long orderId, String orderNo,
                                                 Integer reasonType) {
        try {
            return payRpcService.closePaymentByOrder(tenantId, orderId, orderNo, reasonType);
        } catch (Exception e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_CLOSE_FAILED,
                    Map.of("service", "pay-service", "orderNo", String.valueOf(orderNo),
                            "reason", String.valueOf(e.getMessage())));
        }
    }

    @Override
    public PaymentRpcInfo queryPayment(String paymentNo) {
        try {
            return payRpcService.queryPayment(paymentNo);
        } catch (Exception e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_CLOSE_FAILED,
                    Map.of("service", "pay-service", "paymentNo", String.valueOf(paymentNo),
                            "reason", String.valueOf(e.getMessage())));
        }
    }

    @Override
    public RefundRpcInfo refund(String idempotencyKey, RefundRpcRequest request) {
        try {
            return payRpcService.refund(idempotencyKey, request);
        } catch (Exception e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_RPC_FAILED,
                    Map.of("service", "pay-service", "orderNo", String.valueOf(request.getOrderNo()),
                            "reason", String.valueOf(e.getMessage())));
        }
    }

    @Override
    public PaymentAttemptRpcInfo executePayment(String idempotencyKey, ExecutePaymentRpcRequest request) {
        try {
            return payRpcService.executePayment(idempotencyKey, request);
        } catch (Exception e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_EXECUTE_FAILED,
                    Map.of("service", "pay-service", "paymentNo", String.valueOf(request.getPaymentNo()),
                            "reason", String.valueOf(e.getMessage())));
        }
    }

    @Override
    public PaymentAttemptRpcInfo repayPayment(String idempotencyKey, String paymentNo, String providerType,
                                              String paymentMethod) {
        try {
            return payRpcService.repayPayment(idempotencyKey, paymentNo, providerType, paymentMethod);
        } catch (Exception e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_PAYMENT_EXECUTE_FAILED,
                    Map.of("service", "pay-service", "paymentNo", String.valueOf(paymentNo),
                            "reason", String.valueOf(e.getMessage())));
        }
    }
}
