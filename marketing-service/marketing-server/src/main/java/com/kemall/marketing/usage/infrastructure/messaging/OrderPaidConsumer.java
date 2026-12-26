package com.kemall.marketing.usage.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.usage.application.service.BenefitEventAppService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 订单支付成功事件消费者（trade-service Outbox 投递，主题 trade-order-paid）。
 *
 * <p>事件载荷至少包含 {@code tenantId}、{@code orderNo}，可选 {@code paidAtMillis}。
 * 处理为核销营销权益；业务拒绝仅记录日志并 ack，基础设施异常交由容器重投。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderPaidConsumer {

    public static final String TOPIC = "trade-order-paid";

    private final BenefitEventAppService benefitEventAppService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = TOPIC)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) throws Exception {
        JsonNode payload = objectMapper.readTree(record.value());
        long tenantId = payload.path("tenantId").asLong();
        String orderNo = payload.path("orderNo").asText("");
        if (tenantId <= 0 || orderNo.isBlank()) {
            log.warn("[MARKETING][USAGE] 支付成功事件缺少 tenantId/orderNo，忽略 offset={}", record.offset());
            acknowledgment.acknowledge();
            return;
        }
        LocalDateTime paidAt = resolvePaidAt(payload);
        try {
            benefitEventAppService.confirmUsage(tenantId, orderNo, paidAt);
        } catch (MarketingBusinessException e) {
            log.error("[MARKETING][USAGE] 权益核销被拒绝 orderNo={} code={} msg={}",
                    orderNo, e.getCode(), e.getMessage());
            acknowledgment.acknowledge();
            return;
        }
        acknowledgment.acknowledge();
        log.info("[MARKETING][USAGE] 支付成功事件处理完成 orderNo={}", orderNo);
    }

    private LocalDateTime resolvePaidAt(JsonNode payload) {
        JsonNode node = payload.path("paidAtMillis");
        if (node.isMissingNode() || node.isNull()) {
            return LocalDateTime.now();
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(node.asLong()), ZoneId.systemDefault());
    }
}
