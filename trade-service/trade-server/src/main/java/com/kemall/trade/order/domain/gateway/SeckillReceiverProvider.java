package com.kemall.trade.order.domain.gateway;

import com.kemall.trade.order.domain.model.OrderReceiver;

/**
 * 秒杀订单收货地址提供者。
 *
 * <p>秒杀下单由系统消费消息触发，没有前端请求携带地址，因此需要单独的地址来源。
 * 当前为测试桩实现；后续接入地址模块时替换实现即可，调用方不变。</p>
 */
public interface SeckillReceiverProvider {

    /**
     * 生成订单收货地址快照。
     */
    OrderReceiver receiverFor(long tenantId, long shopId, long orderId);
}
