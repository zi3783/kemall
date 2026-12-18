package com.kemall.trace.order.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.trace.order.application.service.FulfillmentAppService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * 履约发货事件消费者。
 *
 * <p>事件契约（Fulfillment 服务后续阶段投递，本阶段仅消费）：
 * {@code {"orderNo":"TO...","tenantId":1,"shopId":2,"partial":true,"shippedAt":...}}。
 * partial=true 表示部分发货（履约进度 1），false 表示全部发货（履约进度 2）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FulfillmentShippedConsumer {

    public static final String TOPIC = "fulfillment-order-shipped";

    private final FulfillmentAppService fulfillmentAppService;

    private final ObjectMapper objectMapper;

    @KafkaListener(topics = TOPIC)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment)
            throws Exception {
        JsonNode payload = objectMapper.readTree(record.value());
        long tenantId = payload.path("tenantId").asLong();
        String orderNo = payload.path("orderNo").asText();
        boolean partial = payload.path("partial").asBoolean(false);
        if (orderNo.isBlank()) {
            log.warn("[TRACE][FULFILLMENT] 发货事件缺少 orderNo，忽略 offset={}", record.offset());
            acknowledgment.acknowledge();
            return;
        }
        fulfillmentAppService.onShipped(tenantId, orderNo, partial);
        acknowledgment.acknowledge();
        log.info("[TRACE][FULFILLMENT] 发货事件处理完成 orderNo={} partial={}", orderNo, partial);
    }
}
