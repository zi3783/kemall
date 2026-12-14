package com.kemall.trace.order.infrastructure.rpc;

import com.kemall.cart.api.dto.cartcheckout.CheckoutPreviewInfo;
import com.kemall.cart.api.dto.cartcheckout.CheckoutPreviewRequest;
import com.kemall.cart.api.rpc.CartCheckoutRpcService;
import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;
import com.kemall.trace.order.domain.gateway.CartCheckoutGateway;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 购物车结算网关 Dubbo 实现。
 */
@Component
public class CartCheckoutGatewayImpl implements CartCheckoutGateway {

    @DubboReference(check = false, timeout = 5000, retries = 0)
    private CartCheckoutRpcService cartCheckoutRpcService;

    @Override
    public CheckoutPreviewInfo preview(long userId, Long shopId, String currency) {
        CheckoutPreviewRequest request = new CheckoutPreviewRequest();
        request.setCurrency(currency);
        try {
            return cartCheckoutRpcService.preview(userId, request);
        } catch (OrderBusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_UPSTREAM_RPC_FAILED,
                    Map.of("service", "cart-service", "reason", String.valueOf(e.getMessage())));
        }
    }
}
