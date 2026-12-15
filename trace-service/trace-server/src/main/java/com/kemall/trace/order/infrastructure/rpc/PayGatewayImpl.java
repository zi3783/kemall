package com.kemall.trace.order.infrastructure.rpc;

import com.kemall.pay.api.rpc.PayRpcService;
import com.kemall.pay.api.rpc.dto.PaymentRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcRequest;
import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;
import com.kemall.trace.order.domain.gateway.PayGateway;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 支付服务网关 Dubbo 实现。
 *
 * <p>pay-server 尚未实现：{@code check=false} 允许启动期无 Provider，
 * 运行期调用会抛 RPC 异常并由上层转换为 45053 / 45056（取消流程置
 * cancel_status=4 异常待恢复，Pay 接入后同幂等键重试即可恢复）。</p>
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
}
