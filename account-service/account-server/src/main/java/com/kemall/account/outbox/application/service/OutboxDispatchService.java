package com.kemall.account.outbox.application.service;

import com.kemall.account.outbox.domain.model.OutboxMessage;
import com.kemall.account.outbox.domain.repository.OutboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Outbox 投递服务：定时扫描与事务提交后立即投递共用同一套逻辑。
 *
 * <p>并发控制：outbox_message 无租约列，多实例与「定时 / 立即」两条通道共享同一把
 * Redisson 锁（见 {@link OutboxDispatchJob} 与 {@link OutboxImmediateTrigger}），
 * 同一时刻只有一个派发者，因此不会重复发送；进程崩溃发生在 Kafka 确认后、标记前时
 * 会重复发送（at-least-once），由下游按 event_id 幂等消费。</p>
 *
 * <p>失败处理：retry_count+1 并按指数退避（base × 2^(n-1)，上限 retry-max-seconds）
 * 重新到期；超过 max-retry 置为投递失败（status=2）并保留 last_error，等待人工排查重投。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxDispatchService {

    /** 账户已开户事件 topic */
    public static final String TOPIC_ACCOUNT_OPENED = "account-opened";

    /** 账户状态变更事件 topic */
    public static final String TOPIC_ACCOUNT_STATUS_CHANGED = "account-status-changed";

    /** 账户余额变更事件 topic */
    public static final String TOPIC_ACCOUNT_BALANCE_CHANGED = "account-balance-changed";

    /** 单条发送等待 broker 确认的超时（秒） */
    private static final long SEND_TIMEOUT_SECONDS = 10L;

    private final OutboxRepository outboxRepository;

    private final KafkaTemplate<String, String> kafkaTemplate;

    @Value("${account.outbox.batch-size:100}")
    private int batchSize;

    @Value("${account.outbox.max-retry:8}")
    private int maxRetry;

    @Value("${account.outbox.retry-base-seconds:10}")
    private long retryBaseSeconds;

    @Value("${account.outbox.retry-max-seconds:300}")
    private long retryMaxSeconds;

    @Value("${account.outbox.failed-alert-threshold:10}")
    private int failedAlertThreshold;

    /**
     * 全量投递到期消息（定时任务调用）。
     */
    public void dispatchDueAll() {
        long lastId = 0L;
        while (true) {
            List<OutboxMessage> batch = outboxRepository.scanDue(lastId, batchSize);
            if (batch.isEmpty()) {
                return;
            }
            for (OutboxMessage message : batch) {
                lastId = message.getId();
                dispatchOne(message);
            }
            if (batch.size() < batchSize) {
                return;
            }
        }
    }

    /**
     * 有界投递到期消息（事务提交后立即投递调用）。
     *
     * @return 本轮扫描处理的条数
     */
    public int dispatchDue(int maxMessages) {
        if (maxMessages <= 0) {
            return 0;
        }
        int processed = 0;
        long lastId = 0L;
        while (processed < maxMessages) {
            int limit = Math.min(batchSize, maxMessages - processed);
            List<OutboxMessage> batch = outboxRepository.scanDue(lastId, limit);
            if (batch.isEmpty()) {
                return processed;
            }
            for (OutboxMessage message : batch) {
                lastId = message.getId();
                dispatchOne(message);
                processed++;
            }
            if (batch.size() < limit) {
                return processed;
            }
        }
        return processed;
    }

    /**
     * 投递失败消息数达到阈值时告警（供定时任务调用）。
     */
    public void alertIfFailedExceeded() {
        long failed = outboxRepository.countFailed();
        if (failed >= failedAlertThreshold) {
            log.error("[ACCOUNT][OUTBOX][ALERT] 投递失败消息积压 failed={} threshold={}，"
                    + "请通过 /v1/account/platform/outbox/failed 排查并重投", failed, failedAlertThreshold);
        }
    }

    private void dispatchOne(OutboxMessage message) {
        try {
            String topic = resolveTopic(message.getEventType());
            kafkaTemplate.send(topic, message.getEventId(), message.getPayload())
                    .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            outboxRepository.markPublished(message.getId(), LocalDateTime.now());
        } catch (Exception e) {
            int retry = message.getRetryCount() + 1;
            String error = truncate(e.getMessage() == null ? e.getClass().getSimpleName()
                    : e.getMessage(), 1000);
            if (retry >= maxRetry) {
                outboxRepository.markFailed(message.getId(), retry, error);
                log.error("[ACCOUNT][OUTBOX] 投递失败超过上限，置为失败待人工处理 eventId={} type={}"
                                + " retry={} error={}", message.getEventId(), message.getEventType(),
                        retry, error);
                return;
            }
            LocalDateTime nextRetryAt = LocalDateTime.now().plusSeconds(backoffSeconds(retry));
            outboxRepository.markRetry(message.getId(), retry, nextRetryAt, error);
            log.warn("[ACCOUNT][OUTBOX] 投递失败 eventId={} type={} retry={} nextRetryAt={} error={}",
                    message.getEventId(), message.getEventType(), retry, nextRetryAt, error);
        }
    }

    /**
     * 指数退避：base × 2^(retry-1)，上限 retry-max-seconds。
     */
    private long backoffSeconds(int retry) {
        int shift = Math.min(Math.max(retry - 1, 0), 10);
        long delay = retryBaseSeconds << shift;
        return Math.min(delay, retryMaxSeconds);
    }

    private String resolveTopic(String eventType) {
        return switch (eventType) {
            case OutboxMessage.EVENT_ACCOUNT_OPENED -> TOPIC_ACCOUNT_OPENED;
            case OutboxMessage.EVENT_ACCOUNT_STATUS_CHANGED -> TOPIC_ACCOUNT_STATUS_CHANGED;
            case OutboxMessage.EVENT_ACCOUNT_BALANCE_CHANGED -> TOPIC_ACCOUNT_BALANCE_CHANGED;
            default -> throw new IllegalArgumentException("未注册的事件类型: " + eventType);
        };
    }

    private String truncate(String text, int maxLength) {
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }
}
