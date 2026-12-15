package com.kemall.trace.outbox.application.job;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.trace.outbox.domain.model.OutboxMessage;
import com.kemall.trace.outbox.domain.repository.OutboxRepository;
import com.kemall.trace.order.domain.model.TradeOrder;
import com.kemall.trace.order.domain.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Outbox 到期消息投递定时任务。
 *
 * <p>每 30 秒扫描到期消息（status IN (0,3) 且 next_retry_at &lt;= now，
 * 延时由本扫描器承担：支付超时事件在 payment_deadline 到期后才投递 Kafka）。</p>
 *
 * <p>并发控制：Redisson 分布式锁 {@code trace:job:outbox-dispatch} 保证多实例单轮互斥；
 * 单条消息通过原子条件 UPDATE（0/3 → 1 投递中）抢占，抢占失败跳过。</p>
 *
 * <p>重试：投递失败 retry_count+1 并按 2^retry 分钟退避；达到 10 次置死信（4）。
 * 投递成功后回写订单 timeout_message_status=1（仅超时事件）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxDispatchJob {

    private static final String LOCK_KEY = "trace:job:outbox-dispatch";

    private static final int BATCH_SIZE = 100;

    private static final int MAX_RETRY = 10;

    /** 创建支付单事件 topic（pay-service 消费） */
    public static final String TOPIC_ORDER_PAYMENT_CREATE = "trade-order-payment-create";

    /** 超时取消事件 topic（trace-service 自身消费） */
    public static final String TOPIC_ORDER_PAYMENT_TIMEOUT = "trade-order-timeout";

    private final RedissonClient redissonClient;

    private final OutboxRepository outboxRepository;

    private final OrderRepository orderRepository;

    private final KafkaTemplate<String, String> kafkaTemplate;

    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelay = 30_000, initialDelay = 15_000)
    public void schedule() {
        RLock lock = redissonClient.getLock(LOCK_KEY);
        boolean locked;
        try {
            locked = lock.tryLock(0, 120_000, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (!locked) {
            return;
        }
        try {
            dispatch();
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void dispatch() {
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

    private void dispatchOne(OutboxMessage message) {
        // 原子抢占：已被其他实例/其他轮次处理则跳过
        int rows = outboxRepository.markDispatching(message.getId(), LocalDateTime.now().plusMinutes(2));
        if (rows == 0) {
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
        throw new IllegalArgumentException("未注册的事件类型: " + eventType);
    }
}
