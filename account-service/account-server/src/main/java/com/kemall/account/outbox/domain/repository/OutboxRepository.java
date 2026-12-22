package com.kemall.account.outbox.domain.repository;

import com.kemall.account.outbox.domain.model.OutboxMessage;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Outbox 仓储端口（事件与业务同事务写入）。
 *
 * <p>投递状态迁移均为条件更新：只有待投递（0）的消息可被标记已投递 / 重试 / 失败，
 * 避免并发轮次或人工处置后被覆盖。</p>
 */
public interface OutboxRepository {

    void save(OutboxMessage message);

    Optional<OutboxMessage> findById(long id);

    /**
     * 游标扫描待投递且到期的消息。
     */
    List<OutboxMessage> scanDue(long lastId, int limit);

    /**
     * 标记已投递。
     */
    void markPublished(long id, LocalDateTime publishedAt);

    /**
     * 记录失败并安排重试。
     */
    void markRetry(long id, int retryCount, LocalDateTime nextRetryAt, String lastError);

    /**
     * 超过重试上限置为投递失败。
     */
    void markFailed(long id, int retryCount, String lastError);

    /**
     * 投递失败消息数量。
     */
    long countFailed();

    /**
     * 投递失败消息分页（id 倒序）。
     */
    List<OutboxMessage> pageFailed(int offset, int limit);

    /**
     * 人工重投（失败 → 待投递），返回是否生效。
     */
    boolean retryFailed(long id, LocalDateTime now);
}
