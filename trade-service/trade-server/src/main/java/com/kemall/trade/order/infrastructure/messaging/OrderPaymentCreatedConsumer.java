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
 * 支付单创建结果消费者（pay-service 的 Outbox 投递）。
 *
 * <p>事件契约（{@code pay-order-payment-created}）：
 * {@code {"paymentNo":"PAY...","orderNo":"TO...","tenantId":1,"orderId":123,
 * "paymentAttemptNo":1,"paymentStatus":0,"paymentAmount":9900,"paidAmount":0,
 * "currency":"CNY","paidAtMillis":null}}。</p>
 *
 * <p>paymentStatus=0 正常创建（占位 8 → 0 待支付），=4 创建即关闭
 * （关单意图先于创建登记，占位 8 → 3 关闭）。事件按订单号 + 尝试序号幂等。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderPaymentCreatedConsumer {

    public static final String TOPIC = "pay-order-payment-created";

    /** 默认支付尝试序号（首笔支付） */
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
        Integer payStatus = payload.path("paymentStatus").isMissingNode()
                ? null : payload.path("paymentStatus").asInt();
        if (orderNo.isBlank() || paymentNo.isBlank()) {
            log.warn("[TRACE][PAYMENT] 支付单创建事件缺少 orderNo/paymentNo，忽略 offset={}", record.offset());
            acknowledgment.acknowledge();
            return;
        }
        try {
            orderPaymentAppService.onPaymentCreated(tenantId, orderNo, attemptNo, paymentNo, payStatus);
        } catch (OrderBusinessException e) {
            log.error("[TRACE][PAYMENT] 支付单创建事件处理被拒绝 orderNo={} code={} msg={}",
                    orderNo, e.getCode(), e.getMessage());
            acknowledgment.acknowledge();
            return;
        }
        acknowledgment.acknowledge();
        log.info("[TRACE][PAYMENT] 支付单创建事件处理完成 orderNo={} paymentNo={} payStatus={}",
                orderNo, paymentNo, payStatus);
    }
}
