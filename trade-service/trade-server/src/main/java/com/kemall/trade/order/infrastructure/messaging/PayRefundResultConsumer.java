package com.kemall.trade.order.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * 退款结果事件消费者（pay-service Outbox 投递）。
 *
 * <p>本期仅<b>留口</b>：Trade 侧退款落库仍以同步 RPC 返回为准，本消费者只记录日志，
 * 用于后续退款对账/补偿任务的接入点。</p>
 *
 * <p>事件契约（{@code pay-order-refund-result}）：
 * {@code {"refundNo":"RF...","tradeRefundOrderId":123,"tradeRefundNo":"RF...","tenantId":1,
 * "paymentNo":"PAY...","refundAmount":9900,"refundStatus":2,"refundedAmount":9900,
 * "paymentStatus":5,"successAtMillis":...}}。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PayRefundResultConsumer {

    public static final String TOPIC = "pay-order-refund-result";

    private final ObjectMapper objectMapper;

    @KafkaListener(topics = TOPIC)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment)
            throws Exception {
        JsonNode payload = objectMapper.readTree(record.value());
        String refundNo = payload.path("refundNo").asText();
        String tradeRefundNo = payload.path("tradeRefundNo").asText();
        String paymentNo = payload.path("paymentNo").asText();
        int refundStatus = payload.path("refundStatus").asInt();
        long refundAmount = payload.path("refundAmount").asLong();
        log.info("[TRACE][REFUND] 退款结果事件（留口，仅记录） refundNo={} tradeRefundNo={} paymentNo={} "
                        + "refundStatus={} refundAmount={}", refundNo, tradeRefundNo, paymentNo,
                refundStatus, refundAmount);
        acknowledgment.acknowledge();
    }
}
