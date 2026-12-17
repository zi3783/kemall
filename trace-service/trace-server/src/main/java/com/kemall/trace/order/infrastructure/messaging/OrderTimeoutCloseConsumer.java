package com.kemall.trace.order.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.trace.order.application.service.OrderTimeoutCloseAppService;
import com.kemall.trace.outbox.application.service.OutboxDispatchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * 订单支付超时事件消费者（最小闭环）。
 *
 * <p>载荷：{@code {"orderNo":..,"tenantId":..,"shopId":..,"orderId":..}}。
 * 仅当订单仍为 20 待支付时执行关单 + 释放预占；其他状态幂等忽略。
 * 处理成功才 ack（enable-auto-commit=false）；异常抛出由容器按默认
 * 重试/错误处理器处理，消费侧幂等兜底。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderTimeoutCloseConsumer {

    private final OrderTimeoutCloseAppService orderTimeoutCloseAppService;

    private final ObjectMapper objectMapper;

    @KafkaListener(topics = OutboxDispatchService.TOPIC_ORDER_PAYMENT_TIMEOUT)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment)
            throws Exception {
        JsonNode payload = objectMapper.readTree(record.value());
        long tenantId = payload.path("tenantId").asLong();
        String orderNo = payload.path("orderNo").asText();
        if (orderNo.isBlank()) {
            log.warn("[TRACE][TIMEOUT] 超时事件缺少 orderNo，忽略 offset={}", record.offset());
            acknowledgment.acknowledge();
            return;
        }
        orderTimeoutCloseAppService.closeByTimeout(tenantId, orderNo);
        acknowledgment.acknowledge();
        log.info("[TRACE][TIMEOUT] 超时关单处理完成 orderNo={}", orderNo);
    }
}
