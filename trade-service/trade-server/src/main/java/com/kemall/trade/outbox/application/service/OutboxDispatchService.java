package com.kemall.trade.outbox.application.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.trade.order.domain.model.TradeOrder;
import com.kemall.trade.order.domain.repository.OrderRepository;
import com.kemall.trade.outbox.domain.model.OutboxMessage;
import com.kemall.trade.outbox.domain.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Outbox 投递服务：定时扫描与事务提交后立即投递共用同一套投递逻辑。
 *
 * <p>并发安全不依赖调用方加锁：单条消息通过 {@code markDispatching} 原子条件 UPDATE
 * （0/3 → 1，或租约过期的 1）抢占，抢占失败即跳过。因此定时任务与立即投递、
 * 多实例之间即使同时扫描也不会重复发送，正确性由行级 CAS + uk_event_id +
 * 消费端幂等共同保证。</p>
 *
 * <p>重试：投递失败 retry_count+1 并按 2^retry 分钟退避；达到 10 次置死信（4）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxDispatchService {

    /** 单批扫描上限（防 OOM） */
    private static final int BATCH_SIZE = 100;

    private static final int MAX_RETRY = 10;

    /** 抢占租约（分钟）：到期后允许其他轮次接管崩溃实例遗留的投递中消息 */
    private static final long LEASE_MINUTES = 2;

    /** 创建支付单事件 topic（pay-service 消费） */
    public static final String TOPIC_ORDER_PAYMENT_CREATE = "trade-order-payment-create";

    /** 超时取消事件 topic（trace-service 自身消费） */
    public static final String TOPIC_ORDER_PAYMENT_TIMEOUT = "trade-order-timeout";

    /** 订单已支付事件 topic（fulfill-service 消费，创建履约单） */
    public static final String TOPIC_ORDER_PAID = "trade-order-paid";

    /** 退款请求 topic（pay-service 消费，执行退款；结果经 pay-order-refund-result 回传） */
    public static final String TOPIC_REFUND_REQUEST = "trade-refund-request";

    /** 退款状态变化事件 topic（aftersale-service 消费，推进售后退款进度） */
    public static final String TOPIC_REFUND_STATUS_CHANGED = "trade-refund-status-changed";

    public static final String TOPIC_ORDER_CANCELLED = "trade-order-cancelled";

    private final OutboxRepository outboxRepository;

    private final OrderRepository orderRepository;

    private final KafkaTemplate<String, String> kafkaTemplate;

    private final ObjectMapper objectMapper;

    /**
     * 全量投递到期消息（定时任务调用，带分布式锁）。
     */
    public void dispatchDueAll() {
        long lastId = 0;
        while (true) {
            List<OutboxMessage> batch = outboxRepository.scanDueMessages(lastId, BATCH_SIZE);
            if (batch.isEmpty()) {
                break;
            }
            for (OutboxMessage message : batch) {
                lastId = message.getId();
                dispatchOne(message);
            }
            if (batch.size() < BATCH_SIZE) {
                break;
            }
        }
    }

    /**
     * 有界投递到期消息（事务提交后立即投递调用，不加分布式锁）。
     *
     * <p>单次最多处理 {@code maxMessages} 条：立即投递只服务于「刚写入的少量消息」，
     * 历史积压交给定时扫描，避免一次触发占用过多资源。</p>
     *
     * @return 本轮扫描处理的条数（含抢占失败被跳过的条数）
     */
    public int dispatchDue(int maxMessages) {
        if (maxMessages <= 0) {
            return 0;
        }
        int processed = 0;
        long lastId = 0;
        while (processed < maxMessages) {
            int limit = Math.min(BATCH_SIZE, maxMessages - processed);
            List<OutboxMessage> batch = outboxRepository.scanDueMessages(lastId, limit);
            if (batch.isEmpty()) {
                break;
            }
            for (OutboxMessage message : batch) {
                lastId = message.getId();
                dispatchOne(message);
                processed++;
            }
            if (batch.size() < limit) {
                break;
            }
        }
        return processed;
    }

    /**
     * 投递单条：原子抢占 → 发送 Kafka（同步等待 broker 确认）→ 标记已投递。
     */
    private void dispatchOne(OutboxMessage message) {
        int rows = outboxRepository.markDispatching(message.getId(),
                LocalDateTime.now().plusMinutes(LEASE_MINUTES));
        if (rows == 0) {
            // 已被其他实例/其他轮次抢占
            return;
        }
        try {
            String topic = resolveTopic(message.getEventType());
            kafkaTemplate.send(topic, message.getEventId(), message.getPayload())
                    .get(10, TimeUnit.SECONDS);
            outboxRepository.markDispatched(message.getId(), LocalDateTime.now());
            markOrderTimeoutDispatched(message);
        } catch (Exception e) {
            int retry = (message.getRetryCount() == null ? 0 : message.getRetryCount()) + 1;
            boolean dead = retry >= MAX_RETRY;
            LocalDateTime nextRetry = LocalDateTime.now().plusMinutes(1L << Math.min(retry, 10));
            String error = e.getMessage() == null ? e.getClass().getSimpleName()
                    : e.getMessage().substring(0, Math.min(900, e.getMessage().length()));
            outboxRepository.markRetryOrDead(message.getId(), retry, nextRetry, dead, error);
            log.warn("[TRACE][OUTBOX] 投递失败 eventId={} retry={} dead={}: {}",
                    message.getEventId(), retry, dead, error);
        }
    }

    /**
     * 回写订单超时消息投递状态（仅超时事件；失败不影响投递结果，下轮可对账）。
     */
    private void markOrderTimeoutDispatched(OutboxMessage message) {
        if (!OutboxMessage.EVENT_ORDER_PAYMENT_TIMEOUT.equals(message.getEventType())) {
            return;
        }
        try {
            String orderNo = extractOrderNo(message);
            if (orderNo == null) {
                return;
            }
            orderRepository.findByOrderNo(message.getTenantId(), orderNo)
                    .ifPresent(order -> {
                        order.markTimeoutMessageDispatched();
                        orderRepository.update(order);
                    });
        } catch (Exception e) {
            log.warn("[TRACE][OUTBOX] 回写订单超时投递状态失败 eventId={}: {}",
                    message.getEventId(), e.getMessage());
        }
    }

    /**
     * 从事件载荷解析订单号（消除 eventId 前缀耦合；载荷缺失时返回 null 跳过回写）。
     */
    private String extractOrderNo(OutboxMessage message) {
        try {
            JsonNode payload = objectMapper.readTree(message.getPayload());
            String orderNo = payload.path("orderNo").asText(null);
            return orderNo == null || orderNo.isBlank() ? null : orderNo;
        } catch (Exception e) {
            log.warn("[TRACE][OUTBOX] 解析事件载荷失败 eventId={}: {}", message.getEventId(), e.getMessage());
            return null;
        }
    }

    private String resolveTopic(String eventType) {
        if (OutboxMessage.EVENT_ORDER_PAYMENT_CREATE.equals(eventType)) {
            return TOPIC_ORDER_PAYMENT_CREATE;
        }
        if (OutboxMessage.EVENT_ORDER_PAYMENT_TIMEOUT.equals(eventType)) {
            return TOPIC_ORDER_PAYMENT_TIMEOUT;
        }
        if (OutboxMessage.EVENT_ORDER_PAID.equals(eventType)) {
            return TOPIC_ORDER_PAID;
        }
        if (OutboxMessage.EVENT_REFUND_REQUESTED.equals(eventType)) {
            return TOPIC_REFUND_REQUEST;
        }
        if (OutboxMessage.EVENT_REFUND_STATUS_CHANGED.equals(eventType)) {
            return TOPIC_REFUND_STATUS_CHANGED;
        }
        if (OutboxMessage.EVENT_ORDER_CANCELLED.equals(eventType)) {
            return TOPIC_ORDER_CANCELLED;
        }
        throw new IllegalArgumentException("未注册的事件类型: " + eventType);
    }
}
