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
 * 支付执行成功事件消费者（pay-service Outbox 投递）。
 *
 * <p>事件契约（{@code pay-order-payment-success}）：
 * {@code {"paymentNo":"PAY...","orderNo":"TO...","tenantId":1,"orderId":123,
 * "paymentAttemptNo":1,"providerTransactionNo":"STUB-TXN-...","attemptStatus":2,
 * "paymentStatus":2,"paidAmount":9900,"paymentAmount":9900,"currency":"CNY",
 * "paidAtMillis":...,"finishedAtMillis":...}}。</p>
 *
 * <p>同一 attemptNo 重复投递：幂等跳过。业务拒绝（ORDER_NOT_FOUND）ack + 日志；
 * 基础设施异常（DB/Kafka）让容器重投。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PayPaymentSuccessConsumer {

    public static final String TOPIC = "pay-order-payment-success";

    /** 默认支付尝试序号（事件未带 attemptNo 时兜底） */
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
        long paidAmount = payload.path("paidAmount").asLong();
        Long paidAtMillis = payload.path("paidAtMillis").isMissingNode() || payload.path("paidAtMillis").isNull()
                ? null : payload.path("paidAtMillis").asLong();
        if (orderNo.isBlank() || paymentNo.isBlank()) {
            log.warn("[TRACE][PAYMENT] 支付成功事件缺少 orderNo/paymentNo，忽略 offset={}", record.offset());
            acknowledgment.acknowledge();
            return;
        }
        try {
            orderPaymentAppService.onPaymentSuccess(tenantId, orderNo, attemptNo, paymentNo,
                    paidAmount, paidAtMillis);
        } catch (OrderBusinessException e) {
            log.error("[TRACE][PAYMENT] 支付成功事件处理被拒绝 orderNo={} code={} msg={}",
                    orderNo, e.getCode(), e.getMessage());
            acknowledgment.acknowledge();
            return;
        }
        acknowledgment.acknowledge();
        log.info("[TRACE][PAYMENT] 支付成功事件处理完成 orderNo={} attemptNo={} paidAmount={}",
                orderNo, attemptNo, paidAmount);
    }
}
