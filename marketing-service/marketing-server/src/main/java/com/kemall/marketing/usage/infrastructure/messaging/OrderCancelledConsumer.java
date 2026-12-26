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

import java.time.LocalDateTime;

/**
 * 订单取消/关闭事件消费者（主题 trade-order-cancelled）。
 *
 * <p>事件载荷包含 {@code tenantId}，并至少携带 {@code orderGroupNo} 或 {@code orderNo} 之一，
 * 可选 {@code reason}。收到后释放对应的营销权益锁定。</p>
 *
 * <p>注意：当前 trade-service 尚未投递该主题，需交易侧在取消/超时关单成功后发布，
 * 否则营销侧只能依赖 tcc Cancel 与锁定过期兜底。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderCancelledConsumer {

    public static final String TOPIC = "trade-order-cancelled";

    private static final String DEFAULT_REASON = "订单取消释放营销权益";

    private final BenefitEventAppService benefitEventAppService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = TOPIC)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) throws Exception {
        JsonNode payload = objectMapper.readTree(record.value());
        long tenantId = payload.path("tenantId").asLong();
        String orderGroupNo = payload.path("orderGroupNo").asText("");
        String orderNo = payload.path("orderNo").asText("");
        String reason = payload.path("reason").asText(DEFAULT_REASON);
        if (tenantId <= 0 || (orderGroupNo.isBlank() && orderNo.isBlank())) {
            log.warn("[MARKETING][USAGE] 订单取消事件缺少 tenantId/orderGroupNo/orderNo，忽略 offset={}",
                    record.offset());
            acknowledgment.acknowledge();
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        try {
            if (!orderGroupNo.isBlank()) {
                benefitEventAppService.releaseByOrderGroup(tenantId, orderGroupNo, reason, now);
            } else {
                benefitEventAppService.releaseByOrderNo(tenantId, orderNo, reason, now);
            }
        } catch (MarketingBusinessException e) {
            log.error("[MARKETING][USAGE] 权益释放被拒绝 orderGroupNo={} orderNo={} code={} msg={}",
                    orderGroupNo, orderNo, e.getCode(), e.getMessage());
            acknowledgment.acknowledge();
            return;
        }
        acknowledgment.acknowledge();
        log.info("[MARKETING][USAGE] 订单取消事件处理完成 orderGroupNo={} orderNo={}", orderGroupNo, orderNo);
    }
}
