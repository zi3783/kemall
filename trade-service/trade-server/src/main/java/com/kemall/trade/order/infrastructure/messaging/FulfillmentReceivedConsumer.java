package com.kemall.trade.order.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.trade.order.application.service.FulfillmentAppService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * 履约签收事件消费者。
 *
 * <p>事件契约：{@code {"orderNo":"TO...","tenantId":1,"receivedAt":...}}，
 * 处理为 40 履约中 → 50 已完成。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FulfillmentReceivedConsumer {

    public static final String TOPIC = "fulfillment-order-received";

    private final FulfillmentAppService fulfillmentAppService;

    private final ObjectMapper objectMapper;

    @KafkaListener(topics = TOPIC)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment)
            throws Exception {
        JsonNode payload = objectMapper.readTree(record.value());
        long tenantId = payload.path("tenantId").asLong();
        String orderNo = payload.path("orderNo").asText();
        if (orderNo.isBlank()) {
            log.warn("[TRACE][FULFILLMENT] 签收事件缺少 orderNo，忽略 offset={}", record.offset());
            acknowledgment.acknowledge();
            return;
        }
        fulfillmentAppService.onReceived(tenantId, orderNo);
        acknowledgment.acknowledge();
        log.info("[TRACE][FULFILLMENT] 签收事件处理完成 orderNo={}", orderNo);
    }
}
