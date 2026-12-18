package com.kemall.trace.outbox.domain.repository;

import com.kemall.trace.outbox.domain.model.OutboxMessage;

import java.util.List;

/**
 * Outbox 仓储端口。
 */
public interface OutboxRepository {

    /**
     * 追加事件（与业务同一本地事务）。
     */
    void save(OutboxMessage message);

    /**
     * 游标扫描到期的待投递/待重试消息：
     * status IN (0,3) AND next_retry_at &lt;= now AND id &gt; lastId，按 id 升序。
     *
     * @param limit 单批上限（≤100，防 OOM）
     */
    List<OutboxMessage> scanDueMessages(long lastId, int limit);

    /**
     * 标记投递中（抢占）：仅当状态仍为 0/3 时生效，返回影响行数。
     * 多实例下以行级状态迁移防重复投递。
     */
    int markDispatching(Long id, java.time.LocalDateTime lockedUntil);

    /**
     * 标记已投递。
     */
    void markDispatched(Long id, java.time.LocalDateTime publishedAt);

    /**
     * 投递失败：重试计数 +1，next_retry_at 退避；达到上限置死信。
     */
    void markRetryOrDead(Long id, int retryCount, java.time.LocalDateTime nextRetryAt,
                         boolean dead, String lastError);
}
