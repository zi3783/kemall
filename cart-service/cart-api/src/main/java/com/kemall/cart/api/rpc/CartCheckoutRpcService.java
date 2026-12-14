package com.kemall.cart.api.rpc;

import com.kemall.cart.api.dto.cartcheckout.CheckoutPreviewInfo;
import com.kemall.cart.api.dto.cartcheckout.CheckoutPreviewRequest;

/**
 * 购物车结算 RPC 契约（Dubbo）。
 *
 * <p>供订单服务（trace-service）在下单数据准备阶段调用：按用户维度返回
 * 按店铺分组的可结算商品（含最新价格快照），以及已选中但失效的商品。
 * 只读操作，不参与 TCC 全局事务。</p>
 *
 * <p>Provider 由 cart-server 实现，复用 {@code CartCheckoutAppService.preview}
 * 的既有应用逻辑（含实时重校验与价格刷新）。</p>
 */
public interface CartCheckoutRpcService {

    /**
     * 结算预览。
     *
     * @param userId  当前用户（消费者）ID，由调用方从登录上下文显式传入
     * @param request 预览范围；tenantId/shopId 同时为空表示跨店铺预览
     * @return 按店铺分组的可结算商品与失效商品
     */
    CheckoutPreviewInfo preview(long userId, CheckoutPreviewRequest request);
}
