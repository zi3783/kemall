package com.kemall.trade.order.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.trade.order.application.service.RefundEventAppService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * 退款结果事件消费者（pay-service Outbox 投递，{@code pay-order-refund-result}）。
 *
 * <p>异步退款闭环的落库入口：Trade 受理退款后投递 {@code trade-refund-request}，
 * pay-service 消费执行退款，本消费者据结果推进 Trade 侧状态。</p>
 *
 * <p>事件契约：{@code {"refundNo":"RF...","tradeRefundOrderId":123,"tradeRefundNo":"RF...",
 * "tenantId":1,"paymentNo":"PAY...","refundAmount":9900,"refundStatus":2,
 * "currency":"CNY","providerType":"ACCOUNT","paymentMethod":"BALANCE","accountId":"...",
 * "refundedAmount":9900,"paymentStatus":5,"successAtMillis":...}}。</p>
 *
 * <p>处理语义：</p>
 * <ul>
 *   <li>{@code refundStatus=2} 成功 → 库存补偿（事务外）+ 事务B 落库 + 取消终态 + 退款状态事件；</li>
 *   <li>{@code refundStatus=3/4} 失败/关闭 → 退款单置 4 + 操作记录可重试失败；</li>
 *   <li>{@code refundStatus=0/1/5} 中间态/未知 → 静默跳过（Pay 侧收敛后补发终态结果）；</li>
 *   <li>幂等：退款单已成功/已终态时静默跳过；库存补偿以退款单为幂等键。</li>
 * </ul>
 *
 * <p>位点：业务处理完成提交；异常不提交，由 Kafka 重投（重放幂等）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PayRefundResultConsumer {

    public static final String TOPIC = "pay-order-refund-result";

    /** Pay 退款状态：成功 */
    private static final int REFUND_STATUS_SUCCESS = 2;

    /** Pay 退款状态：明确失败 */
    private static final int REFUND_STATUS_FAILED = 3;

    /** Pay 退款状态：已关闭 */
    private static final int REFUND_STATUS_CLOSED = 4;

    private final RefundEventAppService refundEventAppService;

    private final ObjectMapper objectMapper;

    @KafkaListener(topics = TOPIC)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment)
            throws Exception {
        JsonNode payload = objectMapper.readTree(record.value());
        long tenantId = payload.path("tenantId").asLong();
        long tradeRefundOrderId = payload.path("tradeRefundOrderId").asLong();
        String payRefundNo = payload.path("refundNo").asText();
        int refundStatus = payload.path("refundStatus").asInt(-1);
        if (tenantId <= 0 || tradeRefundOrderId <= 0 || refundStatus < 0) {
            log.warn("[TRACE][REFUND] 退款结果事件载荷不完整，忽略 offset={} payload={}",
                    record.offset(), record.value());
            acknowledgment.acknowledge();
            return;
        }
        log.info("[TRACE][REFUND] 收到退款结果事件 refundNo={} tradeRefundOrderId={} status={} offset={}",
                payRefundNo, tradeRefundOrderId, refundStatus, record.offset());
        switch (refundStatus) {
            case REFUND_STATUS_SUCCESS ->
                    refundEventAppService.onRefundSuccess(tenantId, tradeRefundOrderId, payRefundNo);
            case REFUND_STATUS_FAILED, REFUND_STATUS_CLOSED ->
                    refundEventAppService.onRefundFailed(tenantId, tradeRefundOrderId,
                            "Pay退款未成功 status=" + refundStatus + " payRefundNo=" + payRefundNo);
            default ->
                    log.debug("[TRACE][REFUND] 退款中间态事件静默 refundNo={} status={}",
                            payRefundNo, refundStatus);
        }
        acknowledgment.acknowledge();
    }
}
