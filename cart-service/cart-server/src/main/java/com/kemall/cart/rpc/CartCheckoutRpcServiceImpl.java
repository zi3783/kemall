package com.kemall.cart.rpc;

import com.kemall.cart.api.dto.cartcheckout.CheckoutPreviewInfo;
import com.kemall.cart.api.dto.cartcheckout.CheckoutPreviewRequest;
import com.kemall.cart.api.rpc.CartCheckoutRpcService;
import com.kemall.cart.cartcheckout.application.service.CartCheckoutAppService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

/**
 * 购物车结算 RPC Provider。
 *
 * <p>薄壳：仅做参数透传，业务逻辑全部复用 {@link CartCheckoutAppService}；
 * 异常由全局 KemallRpcExceptionFilter 统一转换。调用方（trace-service）在下单
 * 数据准备阶段以消费者用户身份调用，只读、不参与 TCC 全局事务。</p>
 */
@DubboService
@RequiredArgsConstructor
public class CartCheckoutRpcServiceImpl implements CartCheckoutRpcService {

    private final CartCheckoutAppService cartCheckoutAppService;

    @Override
    public CheckoutPreviewInfo preview(long userId, CheckoutPreviewRequest request) {
        return cartCheckoutAppService.preview(userId, request);
    }
}
