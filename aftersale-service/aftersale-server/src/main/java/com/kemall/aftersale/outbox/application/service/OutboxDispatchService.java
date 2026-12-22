package com.kemall.aftersale.outbox.application.service;

import com.kemall.aftersale.outbox.domain.model.OutboxMessage;
import com.kemall.aftersale.outbox.domain.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Outbox 投递服务：定时扫描与事务提交后立即投递共用同一套投递逻辑。
 *
 * <p>并发安全不依赖调用方加锁：单条消息通过 {@code markDispatching} 原子条件 UPDATE
 * （0/3 → 1，或租约过期的 1）抢占，并写入 locked_until 租约；抢占失败即跳过。
 * 因此定时任务与立即投递、多实例之间即使同时扫描也不会重复发送。</p>
 *
 * <p>重试：投递失败 retry_count+1 并按 2^retry 分钟退避；达到 10 次置死信（4）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxDispatchService {

    private static final int MAX_RETRY = 10;

    /** 抢占租约（分钟）：到期后允许其他轮次接管崩溃实例遗留的投递中消息 */
    private static final long LEASE_MINUTES = 2;

    /** 售后单已申请事件 topic（交易服务可消费，V1 先登记留给下游） */
    public static final String TOPIC_AFTERSALE_APPLIED = "aftersale-applied";

    /** 审核通过事件 topic */
    public static final String TOPIC_AFTERSALE_APPROVED = "aftersale-approved";

    /** 审核拒绝事件 topic */
    public static final String TOPIC_AFTERSALE_REJECTED = "aftersale-rejected";

    /** 退货包裹已寄出事件 topic */
    public static final String TOPIC_AFTERSALE_RETURN_SHIPPED = "aftersale-return-shipped";

    /** 退货包裹已签收事件 topic */
    public static final String TOPIC_AFTERSALE_RETURN_SIGNED = "aftersale-return-signed";

    /** 验收完成事件 topic */
    public static final String TOPIC_AFTERSALE_INSPECTED = "aftersale-inspected";

    /** 退款单已创建事件 topic */
    public static final String TOPIC_AFTERSALE_REFUND_CREATED = "aftersale-refund-created";

    /** 退款成功事件 topic */
    public static final String TOPIC_AFTERSALE_REFUND_SUCCEEDED = "aftersale-refund-succeeded";

    /** 售后单已完成事件 topic */
    public static final String TOPIC_AFTERSALE_COMPLETED = "aftersale-completed";

    /** 售后单已取消事件 topic */
    public static final String TOPIC_AFTERSALE_CANCELLED = "aftersale-cancelled";

    private final OutboxRepository outboxRepository;

    private final KafkaTemplate<String, String> kafkaTemplate;

    @Value("${aftersale.outbox.batch-size:100}")
    private int batchSize;

    /**
     * 全量投递到期消息（定时任务调用，带分布式锁）。
     */
    public void dispatchDueAll() {
        long lastId = 0;
        while (true) {
            List<OutboxMessage> batch = outboxRepository.scanDueMessages(lastId, batchSize);
            if (batch.isEmpty()) {
                break;
            }
            for (OutboxMessage message : batch) {
                lastId = message.getId();
                dispatchOne(message);
            }
            if (batch.size() < batchSize) {
                break;
            }
        }
    }

    /**
     * 有界投递到期消息（事务提交后立即投递调用，不加分布式锁）。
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
            int limit = Math.min(batchSize, maxMessages - processed);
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
        } catch (Exception e) {
            int retry = (message.getRetryCount() == null ? 0 : message.getRetryCount()) + 1;
            boolean dead = retry >= MAX_RETRY;
            LocalDateTime nextRetry = LocalDateTime.now().plusMinutes(1L << Math.min(retry, 10));
            String error = e.getMessage() == null ? e.getClass().getSimpleName()
                    : e.getMessage().substring(0, Math.min(900, e.getMessage().length()));
            outboxRepository.markRetryOrDead(message.getId(), retry, nextRetry, dead, error);
            log.warn("[AFTERSALE][OUTBOX] 投递失败 eventId={} retry={} dead={}: {}",
                    message.getEventId(), retry, dead, error);
        }
    }

    private String resolveTopic(String eventType) {
        return switch (eventType) {
            case OutboxMessage.EVENT_AFTERSALE_APPLIED -> TOPIC_AFTERSALE_APPLIED;
            case OutboxMessage.EVENT_AFTERSALE_APPROVED -> TOPIC_AFTERSALE_APPROVED;
            case OutboxMessage.EVENT_AFTERSALE_REJECTED -> TOPIC_AFTERSALE_REJECTED;
            case OutboxMessage.EVENT_AFTERSALE_RETURN_SHIPPED -> TOPIC_AFTERSALE_RETURN_SHIPPED;
            case OutboxMessage.EVENT_AFTERSALE_RETURN_SIGNED -> TOPIC_AFTERSALE_RETURN_SIGNED;
            case OutboxMessage.EVENT_AFTERSALE_INSPECTED -> TOPIC_AFTERSALE_INSPECTED;
            case OutboxMessage.EVENT_AFTERSALE_REFUND_CREATED -> TOPIC_AFTERSALE_REFUND_CREATED;
            case OutboxMessage.EVENT_AFTERSALE_REFUND_SUCCEEDED -> TOPIC_AFTERSALE_REFUND_SUCCEEDED;
            case OutboxMessage.EVENT_AFTERSALE_COMPLETED -> TOPIC_AFTERSALE_COMPLETED;
            case OutboxMessage.EVENT_AFTERSALE_CANCELLED -> TOPIC_AFTERSALE_CANCELLED;
            default -> throw new IllegalArgumentException("未注册的事件类型: " + eventType);
        };
    }
}
