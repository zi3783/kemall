package com.kemall.aftersale.outbox.domain.repository;

import com.kemall.aftersale.outbox.domain.model.OutboxMessage;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Outbox 仓储端口。
 */
public interface OutboxRepository {

    void save(OutboxMessage message);

    /**
     * 游标扫描到期消息（含租约已过期的发送中消息）。
     */
    List<OutboxMessage> scanDueMessages(long lastId, int limit);

    /**
     * 原子抢占投递权（待发送/待重试，或租约过期的发送中），返回 1 表示抢占成功。
     */
    int markDispatching(Long id, LocalDateTime leaseUntil);

    void markDispatched(Long id, LocalDateTime publishedAt);

    void markRetryOrDead(Long id, int retryCount, LocalDateTime nextRetryAt, boolean dead, String lastError);
}
