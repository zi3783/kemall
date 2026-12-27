package com.kemall.trade.order.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.trade.order.application.service.SeckillOrderAppService;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.infrastructure.redis.SeckillCatalogReader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * 秒杀下单消费者。
 *
 * <p>事件契约（{@code seckill-order-created}，由消息中心从 Redis Stream 转发）：
 * {@code {"requestNo":"SR...","tenantId":1,"shopId":2,"userId":3,"activityId":4,
 * "seckillSkuId":5,"skuId":6,"quantity":1}}。消息不携带价格与地址：
 * 价格以 Redis 秒杀快照为准，地址由 {@code SeckillReceiverProvider} 提供。</p>
 *
 * <p>ack 语义：</p>
 * <ul>
 *   <li>请求状态非成功（{@code seckill:req} 非 1）：直接 ack，丢弃该消息；</li>
 *   <li>业务失败（商品不可售/配置过期/库存冻结失败）：ack 并记录，不重试；</li>
 *   <li>幂等命中（{@code uk_seckill_request} 冲突）：ack；</li>
 *   <li>基础设施异常：不 ack，交由容器重试。</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeckillOrderConsumer {

    public static final String TOPIC = "seckill-order-created";

    private final SeckillCatalogReader seckillCatalogReader;

    private final SeckillOrderAppService seckillOrderAppService;

    private final ObjectMapper objectMapper;

    @KafkaListener(topics = TOPIC)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment)
            throws Exception {
        JsonNode payload = objectMapper.readTree(record.value());
        String requestNo = payload.path("requestNo").asText();
        long tenantId = payload.path("tenantId").asLong();
        long shopId = payload.path("shopId").asLong();
        long userId = payload.path("userId").asLong();
        long activityId = payload.path("activityId").asLong();
        long seckillSkuId = payload.path("seckillSkuId").asLong();
        long skuId = payload.path("skuId").asLong();
        int quantity = payload.path("quantity").asInt(1);
        if (requestNo.isBlank() || tenantId <= 0 || shopId <= 0 || userId <= 0
                || activityId <= 0 || seckillSkuId <= 0 || skuId <= 0) {
            log.warn("[TRADE][SECKILL] 消息字段缺失，忽略 offset={} payload={}", record.offset(), record.value());
            acknowledgment.acknowledge();
            return;
        }
        if (!seckillCatalogReader.isRequestSucceeded(requestNo)) {
            log.warn("[TRADE][SECKILL] 抢购请求未成功，丢弃消息 requestNo={} offset={}",
                    requestNo, record.offset());
            acknowledgment.acknowledge();
            return;
        }
        try {
            seckillOrderAppService.createOrder(requestNo, tenantId, shopId, userId,
                    activityId, seckillSkuId, skuId, quantity);
        } catch (OrderBusinessException e) {
            log.error("[TRADE][SECKILL] 秒杀下单被拒绝 requestNo={} code={} msg={}",
                    requestNo, e.getCode(), e.getMessage());
            acknowledgment.acknowledge();
            return;
        } catch (DuplicateKeyException e) {
            log.warn("[TRADE][SECKILL] 秒杀请求已生成订单，幂等跳过 requestNo={}", requestNo);
            acknowledgment.acknowledge();
            return;
        }
        acknowledgment.acknowledge();
    }
}
