package com.kemall.trade.order.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.product.api.rpc.ProductSkuSnapshotRpcInfo;
import com.kemall.trade.order.application.dto.OrderDraft;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.gateway.SeckillReceiverProvider;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.order.domain.model.TradeOrderItem;
import com.kemall.trade.order.domain.repository.OrderRepository;
import com.kemall.trade.order.infrastructure.redis.SeckillCatalogReader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 秒杀下单应用服务（Kafka 消费触发）。
 *
 * <p>与普通下单的差异仅在「入参来源」：无购物车、无营销试算、无结算快照；
 * 秒杀价以 Redis 为准，商品必须为 {@code sale_mode=2}。订单构造完成后复用
 * {@link GlobalOrderCreateExecutor} 的 Seata 全局事务（库存 TCC 冻结 + 本地订单落库 + 支付单事件）。</p>
 *
 * <p>幂等三层：Redis {@code seckill:req} 成功态（第一道）→ {@code trade_order.seckill_request_no}
 * 唯一键（第二道）→ TCC 本地分支的 CREATE_ORDER 操作记录 + {@code uk_order_no}（第三道）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SeckillOrderAppService {

    /** 秒杀订单号前缀 */
    private static final String ORDER_NO_PREFIX = "TO";

    private final SeckillCatalogReader seckillCatalogReader;

    private final CheckoutGroupSupport checkoutGroupSupport;

    private final SeckillReceiverProvider seckillReceiverProvider;

    private final OrderRepository orderRepository;

    private final GlobalOrderCreateExecutor globalOrderCreateExecutor;

    @Value("${trace.order.payment-timeout-minutes:30}")
    private int paymentTimeoutMinutes;

    /**
     * 消费一条秒杀请求并创建订单。
     *
     * @return true 表示本次已创建订单；false 表示幂等跳过（订单已存在）
     */
    public boolean createOrder(String requestNo, long tenantId, long shopId, long userId,
                               long activityId, long seckillSkuId, long skuId, int quantity) {
        if (quantity <= 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_SECKILL_MESSAGE_INVALID,
                    Map.of("field", "quantity", "value", quantity));
        }
        if (orderRepository.findBySeckillRequestNo(tenantId, requestNo).isPresent()) {
            log.info("[TRADE][SECKILL] 秒杀请求已生成订单，幂等跳过 requestNo={}", requestNo);
            return false;
        }

        SeckillCatalogReader.SeckillSkuConfig config = seckillCatalogReader.findSkuConfig(seckillSkuId)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_SECKILL_CONFIG_EXPIRED,
                        Map.of("seckillSkuId", seckillSkuId)));
        assertConfigMatches(config, tenantId, shopId, activityId, skuId);

        ProductSkuSnapshotRpcInfo snapshot = checkoutGroupSupport.loadSnapshots(List.of(skuId)).get(skuId);
        checkoutGroupSupport.assertSkuSellable(snapshot, tenantId, shopId, skuId,
                ProductSkuSnapshotRpcInfo.SALE_MODE_SECKILL);
        String currency = snapshot.getCurrency();

        Long orderId = IdWorker.getId();
        String orderNo = ORDER_NO_PREFIX + IdWorker.getId();
        LocalDateTime paymentDeadline = LocalDateTime.now().plusMinutes(paymentTimeoutMinutes);

        TradeOrder order = TradeOrder.create(orderId, tenantId, shopId, userId, null, orderNo,
                currency, paymentDeadline);
        order.setOrderSource(TradeOrder.SOURCE_SECKILL);
        order.setSeckillRequestNo(requestNo);
        order.setSeckillActivityId(activityId);
        order.setSeckillSkuId(seckillSkuId);
        order.attachItem(TradeOrderItem.create(IdWorker.getId(), tenantId, shopId, orderId,
                snapshot.getSpuId(), skuId, snapshot.getSpuName(), snapshot.getSkuName(),
                snapshot.getSpecJson(), snapshot.getMainImage(), quantity, config.price(), 0L));

        OrderDraft draft = OrderDraft.builder()
                .tenantId(tenantId)
                .userId(userId)
                .currency(currency)
                .orders(List.of(order))
                .receivers(List.of(seckillReceiverProvider.receiverFor(tenantId, shopId, orderId)))
                .idempotencyKey(requestNo)
                .requestHash("SECKILL:" + requestNo)
                .build();
        globalOrderCreateExecutor.execute(draft);
        log.info("[TRADE][SECKILL] 秒杀订单创建完成 requestNo={} orderNo={} skuId={} price={}",
                requestNo, orderNo, skuId, config.price());
        return true;
    }

    /**
     * 校验消息与 Redis 秒杀快照一致，且处于可售窗口内。
     */
    private void assertConfigMatches(SeckillCatalogReader.SeckillSkuConfig config, long tenantId,
                                     long shopId, long activityId, long skuId) {
        boolean matched = config.tenantId() == tenantId
                && config.shopId() == shopId
                && config.activityId() == activityId
                && config.skuId() == skuId
                && config.price() > 0
                && config.isSelling(LocalDateTime.now());
        if (!matched) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_SECKILL_CONFIG_EXPIRED,
                    Map.of("seckillSkuId", String.valueOf(config.skuId() == skuId ? skuId : config.skuId()),
                            "activityId", activityId,
                            "status", config.status()));
        }
    }
}
