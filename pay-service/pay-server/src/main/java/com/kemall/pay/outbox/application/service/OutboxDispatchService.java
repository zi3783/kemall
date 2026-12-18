package com.kemall.pay.outbox.application.service;

import com.kemall.pay.outbox.domain.model.OutboxMessage;
import com.kemall.pay.outbox.domain.repository.OutboxRepository;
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
 * <p>pay_db.outbox_message 无独立锁列，抢占期间把 next_retry_at 置为租约到期时间，
 * 实例崩溃遗留的「发送中」可在租约到期后被后续轮次接管。单条消息通过
 * {@code markDispatching} 原子条件 UPDATE 抢占（0/3 → 1，或租约过期的 1），
 * 抢占失败即跳过，因此定时任务与立即投递、多实例之间不会重复发送。</p>
 *
 * <p>重试：投递失败 retry_count+1 并按 2^retry 分钟退避；达到 10 次置死信（4）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxDispatchService {

    private static final int MAX_RETRY = 10;

    /** 抢占租约（分钟）：到期后允许其他轮次接管 */
    private static final long LEASE_MINUTES = 2;

    /** 支付单创建完成事件 topic（交易服务消费，回写订单支付关联记录） */
    public static final String TOPIC_PAYMENT_CREATED = "pay-order-payment-created";

    /** 支付执行成功事件 topic（交易服务消费，驱动订单入账：20 待支付 → 30 已支付） */
    public static final String TOPIC_PAYMENT_SUCCESS = "pay-order-payment-success";

    /** 支付执行失败事件 topic（交易服务消费，仅记日志） */
    public static final String TOPIC_PAYMENT_FAILED = "pay-order-payment-failed";

    /** 退款结果事件 topic（交易服务消费，仅记日志；落库仍靠同步 RPC 返回） */
    public static final String TOPIC_REFUND_RESULT = "pay-order-refund-result";

    private final OutboxRepository outboxRepository;

    private final KafkaTemplate<String, String> kafkaTemplate;

    @Value("${pay.outbox.batch-size:100}")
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
            log.warn("[PAY][OUTBOX] 投递失败 eventId={} retry={} dead={}: {}",
                    message.getEventId(), retry, dead, error);
        }
    }

    private String resolveTopic(String eventType) {
        if (OutboxMessage.EVENT_PAYMENT_CREATED.equals(eventType)) {
            return TOPIC_PAYMENT_CREATED;
        }
        if (OutboxMessage.EVENT_PAYMENT_SUCCESS.equals(eventType)) {
            return TOPIC_PAYMENT_SUCCESS;
        }
        if (OutboxMessage.EVENT_PAYMENT_FAILED.equals(eventType)) {
            return TOPIC_PAYMENT_FAILED;
        }
        if (OutboxMessage.EVENT_REFUND_RESULT.equals(eventType)) {
            return TOPIC_REFUND_RESULT;
        }
        throw new IllegalArgumentException("未注册的事件类型: " + eventType);
    }
}
