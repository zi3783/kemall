package com.kemall.trade.order.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.trade.order.application.service.OrderPaymentAppService;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * 支付执行失败事件消费者（pay-service Outbox 投递）。
 *
 * <p>事件契约（{@code pay-order-payment-failed}）：同 PAYMENT_SUCCESS 基础字段
 * + {@code errorCode} / {@code errorMessage}。</p>
 *
 * <p>本阶段仅标记支付记录为 FAILED + 记日志，不驱动退款。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PayPaymentFailedConsumer {

    public static final String TOPIC = "pay-order-payment-failed";

    private static final int DEFAULT_ATTEMPT_NO = 1;

    private final OrderPaymentAppService orderPaymentAppService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = TOPIC)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment)
            throws Exception {
        JsonNode payload = objectMapper.readTree(record.value());
        String orderNo = payload.path("orderNo").asText();
        String paymentNo = payload.path("paymentNo").asText();
        long tenantId = payload.path("tenantId").asLong();
        int attemptNo = payload.path("paymentAttemptNo").asInt(DEFAULT_ATTEMPT_NO);
        String errorCode = payload.path("errorCode").asText(null);
        String errorMessage = payload.path("errorMessage").asText(null);
        if (orderNo.isBlank()) {
            log.warn("[TRACE][PAYMENT] 支付失败事件缺少 orderNo，忽略 offset={}", record.offset());
            acknowledgment.acknowledge();
            return;
        }
        try {
            orderPaymentAppService.onPaymentFailed(tenantId, orderNo, attemptNo, paymentNo,
                    errorCode, errorMessage);
        } catch (OrderBusinessException e) {
            log.error("[TRACE][PAYMENT] 支付失败事件处理被拒绝 orderNo={} code={} msg={}",
                    orderNo, e.getCode(), e.getMessage());
            acknowledgment.acknowledge();
            return;
        }
        acknowledgment.acknowledge();
        log.info("[TRACE][PAYMENT] 支付失败事件处理完成 orderNo={} attemptNo={}", orderNo, attemptNo);
    }
}
