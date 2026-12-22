package com.kemall.account.outbox.domain.repository;

import com.kemall.account.outbox.domain.model.OutboxMessage;

import java.util.Optional;

/**
 * Outbox 仓储端口（事件与业务同事务写入）。
 *
 * <p>投递扫描、重试与状态回写随 Outbox 投递能力（第 5 阶段：幂等、流水与事件）补齐。</p>
 */
public interface OutboxRepository {

    void save(OutboxMessage message);

    Optional<OutboxMessage> findById(long id);
}
