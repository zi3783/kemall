package com.kemall.aftersale.aftersale.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.aftersale.aftersale.application.service.RefundProgressTxService;
import com.kemall.aftersale.refund.domain.model.RefundRecordStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * Trade 退款状态变化事件消费者（topic trade-refund-status-changed）。
 *
 * <p>事件契约（Trade Outbox 同事务写入）：{@code {tenantId, shopId, orderId,
 * refundOrderId, refundNo, refundStatus, refundAmount, fullyRefunded, occurredAtMillis}}。
 * 事件 ID = REFUND-STATUS:{refundNo}:{status}（一张退款单每个状态只发一次）。</p>
 *
 * <p>推进语义：3 成功 → 明细 refunding→refunded，全退完主单 90→110 完成并发布
 * REFUND_SUCCEEDED / COMPLETED 事件；4 失败 / 5 关闭 → 明细回滚、主单 90→80
 * 处理中（可重新发起）。0/1/2 中间态静默（记录状态由创建时落定）。
 * 处理成功才提交位点；处理异常不提交，由 Kafka 重投（重放幂等：记录已达目标
 * 状态时静默跳过）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TradeRefundStatusConsumer {

    public static final String TOPIC = "trade-refund-status-changed";

    /** Trade 退款状态：成功 */
    private static final int REFUND_STATUS_SUCCESS = 3;

    /** Trade 退款状态：失败 */
    private static final int REFUND_STATUS_FAILED = 4;

    /** Trade 退款状态：关闭 */
    private static final int REFUND_STATUS_CLOSED = 5;

    private final RefundProgressTxService refundProgressTxService;

    private final ObjectMapper objectMapper;

    @KafkaListener(topics = TOPIC)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment)
            throws Exception {
        JsonNode payload = objectMapper.readTree(record.value());
        long tenantId = payload.path("tenantId").asLong();
        String refundNo = payload.path("refundNo").asText();
        int refundStatus = payload.path("refundStatus").asInt(-1);
        if (tenantId <= 0 || refundNo.isBlank() || refundStatus < 0) {
            log.warn("[AFTERSALE][MQ] 退款状态事件载荷不完整，忽略 topic={} partition={} offset={}",
                    TOPIC, record.partition(), record.offset());
            acknowledgment.acknowledge();
            return;
        }
        try {
            switch (refundStatus) {
                case REFUND_STATUS_SUCCESS -> refundProgressTxService.onRefundSuccess(tenantId, refundNo);
                case REFUND_STATUS_FAILED -> refundProgressTxService.onRefundFailed(tenantId, refundNo,
                        "Trade 退款失败", RefundRecordStatus.FAILED);
                case REFUND_STATUS_CLOSED -> refundProgressTxService.onRefundFailed(tenantId, refundNo,
                        "Trade 退款单已关闭", RefundRecordStatus.CLOSED);
                default -> log.debug("[AFTERSALE][MQ] 退款中间态事件静默 refundNo={} status={}",
                        refundNo, refundStatus);
            }
            acknowledgment.acknowledge();
            log.info("[AFTERSALE][MQ] 退款状态事件处理完成 refundNo={} status={} partition={} offset={}",
                    refundNo, refundStatus, record.partition(), record.offset());
        } catch (Exception e) {
            // 不提交位点：Kafka 重投，推进事务以记录状态幂等兜底
            log.error("[AFTERSALE][MQ] 退款状态事件处理失败 refundNo={} status={} offset={}",
                    refundNo, refundStatus, record.offset(), e);
            throw e;
        }
    }
}
