package com.kemall.pay.outbox.domain.repository;

import com.kemall.pay.outbox.domain.model.OutboxMessage;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Outbox 仓储端口。
 */
public interface OutboxRepository {

    void save(OutboxMessage message);

    /**
     * 游标扫描到期消息（status 0/1/3 且 next_retry_at 已到期；1 为租约过期的残留抢占）。
     */
    List<OutboxMessage> scanDueMessages(long lastId, int limit);

    /**
     * 抢占投递（原子条件更新，成功返回 1）：把 next_retry_at 置为租约到期时间。
     */
    int markDispatching(Long id, LocalDateTime leaseUntil);

    void markDispatched(Long id, LocalDateTime publishedAt);

    void markRetryOrDead(Long id, int retryCount, LocalDateTime nextRetryAt, boolean dead, String lastError);
}
