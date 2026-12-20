package com.kemall.trade.order.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.model.OrderPaymentRecord;
import com.kemall.trade.order.domain.model.OrderReceiver;
import com.kemall.trade.order.domain.model.PaymentRecordStatus;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.order.domain.model.TradeOrderItem;
import com.kemall.trade.order.domain.repository.OrderReceiverRepository;
import com.kemall.trade.order.domain.repository.OrderRepository;
import com.kemall.trade.outbox.application.service.OutboxImmediateTrigger;
import com.kemall.trade.outbox.domain.model.OutboxMessage;
import com.kemall.trade.outbox.domain.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 订单支付关联记录应用服务（消费 pay-service 的支付单创建结果 / 执行结果事件）。
 *
 * <p>下单 Confirm 写入的 8「支付单创建中」占位在 {@link #onPaymentCreated} 终结；
 * 支付执行成功在 {@link #onPaymentSuccess} 驱动订单入账（20 待支付 → 30 已支付）。
 * 失败事件 {@link #onPaymentFailed} 仅记日志，本阶段不驱动退款。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderPaymentAppService {

    /** Pay 支付单状态：4 已关闭（创建即关闭：关单意图先登记） */
    private static final int PAY_STATUS_CLOSED = 4;

    private final OrderRepository orderRepository;

    private final OrderReceiverRepository orderReceiverRepository;

    private final OutboxRepository outboxRepository;

    private final OutboxImmediateTrigger outboxImmediateTrigger;

    private final ObjectMapper objectMapper;

    /**
     * 支付单创建结果回写（幂等）。
     *
     * @param payStatus Pay 支付单状态（0 待支付 / 4 已关闭）
     */
    @Transactional(rollbackFor = Exception.class)
    public void onPaymentCreated(long tenantId, String orderNo, int paymentAttemptNo, String paymentNo,
                                 Integer payStatus) {
        TradeOrder order = orderRepository.findByOrderNoForUpdate(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        OrderPaymentRecord record = findOrNull(order, paymentAttemptNo);
        if (record == null) {
            log.warn("[TRACE][PAYMENT] 支付单创建事件无对应支付记录 orderNo={} attemptNo={} paymentNo={}",
                    orderNo, paymentAttemptNo, paymentNo);
            return;
        }
        PaymentRecordStatus target = payStatus != null && payStatus == PAY_STATUS_CLOSED
                ? PaymentRecordStatus.CLOSED
                : PaymentRecordStatus.UNPAID;
        if (payStatus != null && payStatus != 0 && payStatus != PAY_STATUS_CLOSED) {
            // 创建阶段不应出现已支付：记录告警但仍按待支付投影，等待支付结果事件推进
            log.warn("[TRACE][PAYMENT] 支付单创建事件携带非预期状态 orderNo={} payStatus={}", orderNo, payStatus);
        }
        if (!record.completePlaceholder(paymentNo, target)) {
            // 记录已被关单/支付链路推进：重复事件幂等忽略
            return;
        }
        orderRepository.update(order);
        log.info("[TRACE][PAYMENT] 支付记录占位终结 orderNo={} attemptNo={} paymentNo={} target={}",
                orderNo, paymentAttemptNo, paymentNo, target.code());
    }

    /**
     * 支付执行成功（幂等）：驱动订单入账。
     *
     * <p>同一 attemptNo 重复投递：记录已为 SUCCESS 时直接返回（幂等）。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void onPaymentSuccess(long tenantId, String orderNo, int paymentAttemptNo, String paymentNo,
                                 long paidAmount, Long paidAtMillis) {
        TradeOrder order = orderRepository.findByOrderNoForUpdate(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        OrderPaymentRecord record = findOrNull(order, paymentAttemptNo);
        if (record == null) {
            log.warn("[TRACE][PAYMENT] 支付成功事件无对应支付记录 orderNo={} attemptNo={} paymentNo={}",
                    orderNo, paymentAttemptNo, paymentNo);
            return;
        }
        // 幂等：已成功则跳过
        if (record.getPaymentStatus() == PaymentRecordStatus.SUCCESS) {
            log.info("[TRACE][PAYMENT] 支付成功事件幂等跳过 orderNo={} attemptNo={}", orderNo, paymentAttemptNo);
            return;
        }
        // 绑定 Pay 支付单号（如果还没绑定——PAYMENT_CREATED 事件可能先到但晚于 SUCCESS）
        if ((record.getPaymentNo() == null || record.getPaymentNo().isBlank()) && paymentNo != null) {
            record.setPaymentNo(paymentNo);
        }
        LocalDateTime paidAt = paidAtMillis == null ? LocalDateTime.now()
                : Instant.ofEpochMilli(paidAtMillis).atZone(ZoneId.systemDefault()).toLocalDateTime();
        record.markSuccess(paidAmount, paidAt);
        order.markPaid(paidAmount);
        orderRepository.update(order);
        // 与入账同一本地事务写 ORDER_PAID，履约服务消费后创建履约单（20→30 只发生一次，事件不重复）
        appendOrderPaidOutbox(order, paidAmount, paidAt);
        // 事务提交后立即投递；失败由 30 秒扫描兜底
        outboxImmediateTrigger.trigger();
        log.info("[TRADE][PAYMENT] 订单入账 orderNo={} attemptNo={} paidAmount={} orderStatus={}",
                orderNo, paymentAttemptNo, paidAmount, order.getStatus());
    }

    /**
     * 写订单已支付事件（含订单商品与收货地址快照，履约侧据此建单，不再反查 Trade）。
     */
    private void appendOrderPaidOutbox(TradeOrder order, long paidAmount, LocalDateTime paidAt) {
        OrderReceiver receiver = orderReceiverRepository
                .findByOrderId(order.getTenantId(), order.getId()).orElse(null);
        if (receiver == null) {
            // 历史订单可能没有快照：仍然发事件，履约侧按缺失地址处理（发货前需补录）
            log.warn("[TRADE][PAYMENT] 订单缺少收货地址快照 orderNo={}", order.getOrderNo());
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", order.getTenantId());
        payload.put("shopId", order.getShopId());
        payload.put("orderId", order.getId());
        payload.put("orderNo", order.getOrderNo());
        payload.put("userId", order.getUserId());
        payload.put("currency", order.getCurrency());
        payload.put("paidAmount", paidAmount);
        payload.put("paidAtMillis", paidAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        payload.put("items", toItemPayloads(order.getItems()));
        payload.put("receiver", toReceiverPayload(receiver));
        outboxRepository.save(OutboxMessage.orderPaid(
                OutboxMessage.orderPaidEventId(order.getOrderNo()),
                order.getTenantId(), order.getShopId(), order.getId(), toJson(payload)));
    }

    private List<Map<String, Object>> toItemPayloads(List<TradeOrderItem> items) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (items == null) {
            return result;
        }
        for (TradeOrderItem item : items) {
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("orderItemId", item.getId());
            line.put("spuId", item.getSpuId());
            line.put("skuId", item.getSkuId());
            line.put("spuName", item.getProductName());
            line.put("skuName", item.getSkuName());
            line.put("skuSpec", item.getSkuSpecJson());
            line.put("quantity", item.getQuantity());
            line.put("unitPrice", item.getUnitPrice());
            result.add(line);
        }
        return result;
    }

    private Map<String, Object> toReceiverPayload(OrderReceiver receiver) {
        if (receiver == null) {
            return Map.of();
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("receiverName", receiver.getReceiverName());
        data.put("receiverPhone", receiver.getReceiverPhone());
        data.put("country", receiver.getCountry());
        data.put("state", receiver.getState());
        data.put("city", receiver.getCity());
        data.put("district", receiver.getDistrict());
        data.put("address", receiver.getAddress());
        data.put("postalCode", receiver.getPostalCode());
        return data;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_RECEIVER_REQUIRED,
                    Map.of("rule", "event serialize failed"));
        }
    }

    /**
     * 支付执行失败（幂等）：标记记录为失败，暂不驱动退款。
     *
     * <p>本阶段仅记日志 + 标记 FAILED，后续退款子域启动后由 Trade 侧决定是否自动退款。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void onPaymentFailed(long tenantId, String orderNo, int paymentAttemptNo, String paymentNo,
                                String errorCode, String errorMessage) {
        TradeOrder order = orderRepository.findByOrderNoForUpdate(tenantId, orderNo)
                .orElseThrow(() -> new OrderBusinessException(OrderErrorCode.ORDER_NOT_FOUND,
                        Map.of("orderNo", orderNo)));
        OrderPaymentRecord record = findOrNull(order, paymentAttemptNo);
        if (record == null) {
            log.warn("[TRACE][PAYMENT] 支付失败事件无对应支付记录 orderNo={} attemptNo={} paymentNo={}",
                    orderNo, paymentAttemptNo, paymentNo);
            return;
        }
        if (record.getPaymentStatus() == PaymentRecordStatus.SUCCESS
                || record.getPaymentStatus() == PaymentRecordStatus.CLOSED) {
            // 已终态：成功/关闭 后再收到失败，记录告警后忽略
            log.warn("[TRACE][PAYMENT] 支付失败事件收到时记录已为终态 orderNo={} attemptNo={} status={}",
                    orderNo, paymentAttemptNo, record.getPaymentStatus());
            return;
        }
        if (record.getPaymentStatus() == PaymentRecordStatus.FAILED) {
            log.info("[TRACE][PAYMENT] 支付失败事件幂等跳过 orderNo={} attemptNo={}", orderNo, paymentAttemptNo);
            return;
        }
        record.markFailed();
        orderRepository.update(order);
        log.warn("[TRACE][PAYMENT] 支付记录标记失败 orderNo={} attemptNo={} errorCode={} errorMessage={}",
                orderNo, paymentAttemptNo, errorCode, errorMessage);
    }

    private static OrderPaymentRecord findOrNull(TradeOrder order, int paymentAttemptNo) {
        return order.getPaymentRecords() == null ? null
                : order.getPaymentRecords().stream()
                .filter(item -> item.getPaymentAttemptNo() != null
                        && item.getPaymentAttemptNo() == paymentAttemptNo)
                .findFirst()
                .orElse(null);
    }
}
