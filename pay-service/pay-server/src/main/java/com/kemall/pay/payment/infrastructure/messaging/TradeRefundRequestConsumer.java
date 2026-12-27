package com.kemall.pay.payment.infrastructure.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.pay.api.rpc.dto.RefundRpcInfo;
import com.kemall.pay.api.rpc.dto.RefundRpcRequest;
import com.kemall.pay.payment.application.service.PayRefundAppService;
import com.kemall.pay.payment.domain.exception.PayBusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * 退款请求事件消费者（Trade Outbox 投递，{@code trade-refund-request}）。
 *
 * <p>异步退款闭环的执行入口：Trade 受理退款（建退款单 2 处理中）后投递本事件，
 * 本消费者调用 {@link PayRefundAppService#refund} 执行退款，结果经
 * {@code pay-order-refund-result} 事件回传 Trade 落库。</p>
 *
 * <p>事件契约：{@code {"tenantId":1,"shopId":2,"orderId":123,"orderNo":"TO...",
 * "paymentNo":"PAY...","tradeRefundOrderId":456,"tradeRefundNo":"RF...",
 * "refundAmount":9900,"currency":"CNY","reason":"...","idempotencyKey":"...",
 * "occurredAtMillis":...}}。</p>
 *
 * <p>幂等：幂等键 {@code REFUND:{tradeRefundOrderId}}（Trade 退款单唯一）
 * + {@code uk_tenant_trade_refund_order}，重复投递返回首次结果、不重复退款。</p>
 *
 * <p>位点语义：</p>
 * <ul>
 *   <li>成功 / 业务拒绝（绑定冲突等不可重试）→ 提交位点，避免毒消息阻塞分区；</li>
 *   <li>结果未知（refundStatus=5）→ 提交位点，由 {@code PayRefundUnknownRetryJob} 收敛后补发结果事件；</li>
 *   <li>基础设施异常 → 不提交，由容器重投。</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TradeRefundRequestConsumer {

    public static final String TOPIC = "trade-refund-request";

    /** Pay 退款状态：结果未知（待收敛任务处理） */
    private static final int REFUND_STATUS_UNKNOWN = 5;

    /** 幂等键前缀（与 Trade 退款单 ID 绑定，重投稳定） */
    private static final String IDEMPOTENCY_PREFIX = "REFUND:";

    private final PayRefundAppService payRefundAppService;

    private final ObjectMapper objectMapper;

    @KafkaListener(topics = TOPIC)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment)
            throws Exception {
        JsonNode payload = objectMapper.readTree(record.value());
        String tradeRefundNo = payload.path("tradeRefundNo").asText();
        long tradeRefundOrderId = payload.path("tradeRefundOrderId").asLong();
        String paymentNo = payload.path("paymentNo").asText();
        if (tradeRefundNo.isBlank() || tradeRefundOrderId <= 0 || paymentNo.isBlank()) {
            log.warn("[PAY][KAFKA] 退款请求事件载荷不完整，忽略 offset={} payload={}",
                    record.offset(), record.value());
            acknowledgment.acknowledge();
            return;
        }
        RefundRpcRequest request = new RefundRpcRequest();
        request.setTenantId(payload.path("tenantId").asLong());
        request.setShopId(payload.path("shopId").asLong());
        request.setOrderId(payload.path("orderId").asLong());
        request.setOrderNo(payload.path("orderNo").asText());
        request.setPaymentNo(paymentNo);
        request.setTradeRefundOrderId(tradeRefundOrderId);
        request.setTradeRefundNo(tradeRefundNo);
        request.setRefundAmount(payload.path("refundAmount").asLong());
        request.setCurrency(payload.path("currency").asText());
        request.setReason(payload.path("reason").asText(null));
        try {
            RefundRpcInfo info = payRefundAppService.refund(IDEMPOTENCY_PREFIX + tradeRefundOrderId, request);
            acknowledgment.acknowledge();
            if (info != null && info.getRefundStatus() != null
                    && info.getRefundStatus() == REFUND_STATUS_UNKNOWN) {
                log.warn("[PAY][KAFKA] 退款结果未知，交由收敛任务补发结果 tradeRefundNo={} payRefundNo={}",
                        tradeRefundNo, info.getRefundNo());
            } else {
                log.info("[PAY][KAFKA] 退款请求处理完成 tradeRefundNo={} payRefundNo={} status={}",
                        tradeRefundNo, info == null ? null : info.getRefundNo(),
                        info == null ? null : info.getRefundStatus());
            }
        } catch (PayBusinessException e) {
            // 不可重试的业务拒绝：记日志并提交位点（Trade 侧停留处理中，由对账/人工介入）
            log.error("[PAY][KAFKA] 退款请求被拒绝 tradeRefundNo={} tradeRefundOrderId={} code={} msg={}",
                    tradeRefundNo, tradeRefundOrderId, e.getCode(), e.getMessage());
            acknowledgment.acknowledge();
        }
    }
}
