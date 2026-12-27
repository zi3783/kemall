package com.kemall.trade.order.infrastructure.rpc;

import com.kemall.trade.order.domain.gateway.SeckillReceiverProvider;
import com.kemall.trade.order.domain.model.OrderReceiver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 秒杀收货地址测试桩。
 *
 * <p>地址模块上线前，秒杀订单统一使用配置的测试地址（{@code trace.seckill.receiver-stub.*}）。
 * 接入地址服务后，用真实实现替换本类即可，{@link SeckillReceiverProvider} 契约不变。</p>
 */
@Component
public class SeckillReceiverProviderStub implements SeckillReceiverProvider {

    @Value("${trace.seckill.receiver-stub.name:秒杀测试收货人}")
    private String receiverName;

    @Value("${trace.seckill.receiver-stub.phone:13800000000}")
    private String receiverPhone;

    @Value("${trace.seckill.receiver-stub.country:CN}")
    private String country;

    @Value("${trace.seckill.receiver-stub.state:上海市}")
    private String state;

    @Value("${trace.seckill.receiver-stub.city:上海市}")
    private String city;

    @Value("${trace.seckill.receiver-stub.district:浦东新区}")
    private String district;

    @Value("${trace.seckill.receiver-stub.address:秒杀测试地址 1 号}")
    private String address;

    @Value("${trace.seckill.receiver-stub.postal-code:200120}")
    private String postalCode;

    @Override
    public OrderReceiver receiverFor(long tenantId, long shopId, long orderId) {
        return OrderReceiver.create(com.baomidou.mybatisplus.core.toolkit.IdWorker.getId(),
                tenantId, shopId, orderId, receiverName, receiverPhone, country, state,
                city, district, address, postalCode);
    }
}
