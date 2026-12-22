package com.kemall.account.outbox.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.account.outbox.domain.model.OutboxMessage;
import com.kemall.account.outbox.domain.model.OutboxStatus;
import com.kemall.account.outbox.domain.repository.OutboxRepository;
import com.kemall.account.outbox.infrastructure.persistence.entity.OutboxMessagePO;
import com.kemall.account.outbox.infrastructure.persistence.mapper.OutboxMessageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Outbox 仓储实现（写入与业务同事务；投递状态迁移均为条件更新）。
 */
@Repository
@RequiredArgsConstructor
public class OutboxRepositoryImpl implements OutboxRepository {

    private final OutboxMessageMapper outboxMapper;

    @Override
    public void save(OutboxMessage message) {
        OutboxMessagePO po = toPO(message);
        po.setId(message.getId() == null ? IdWorker.getId() : message.getId());
        outboxMapper.insert(po);
        message.setId(po.getId());
    }

    @Override
    public Optional<OutboxMessage> findById(long id) {
        return Optional.ofNullable(toDomain(outboxMapper.selectById(id)));
    }

    @Override
    public List<OutboxMessage> scanDue(long lastId, int limit) {
        return outboxMapper.scanDue(lastId, limit).stream().map(this::toDomain).toList();
    }

    @Override
    public void markPublished(long id, LocalDateTime publishedAt) {
        outboxMapper.markPublished(id, publishedAt);
    }

    @Override
    public void markRetry(long id, int retryCount, LocalDateTime nextRetryAt, String lastError) {
        outboxMapper.markRetry(id, retryCount, nextRetryAt, lastError);
    }

    @Override
    public void markFailed(long id, int retryCount, String lastError) {
        outboxMapper.markFailed(id, retryCount, lastError);
    }

    @Override
    public long countFailed() {
        return outboxMapper.countFailed();
    }

    @Override
    public List<OutboxMessage> pageFailed(int offset, int limit) {
        return outboxMapper.pageFailed(offset, limit).stream().map(this::toDomain).toList();
    }

    @Override
    public boolean retryFailed(long id, LocalDateTime now) {
        return outboxMapper.retryFailed(id, now) > 0;
    }

    // ------------------------------------------------------------------
    // 映射
    // ------------------------------------------------------------------

    private OutboxMessagePO toPO(OutboxMessage message) {
        OutboxMessagePO po = new OutboxMessagePO();
        po.setId(message.getId());
        po.setTenantId(message.getTenantId());
        po.setShopId(message.getShopId());
        po.setEventId(message.getEventId());
        po.setAggregateType(message.getAggregateType());
        po.setAggregateId(message.getAggregateId());
        po.setAggregateVersion(message.getAggregateVersion());
        po.setEventType(message.getEventType());
        po.setPayload(message.getPayload());
        po.setStatus(message.getStatus() == null ? null : message.getStatus().code());
        po.setRetryCount(message.getRetryCount());
        po.setNextRetryAt(message.getNextRetryAt());
        po.setLastError(message.getLastError());
        po.setCreatedAt(message.getCreatedAt());
        po.setPublishedAt(message.getPublishedAt());
        return po;
    }

    private OutboxMessage toDomain(OutboxMessagePO po) {
        if (po == null) {
            return null;
        }
        return OutboxMessage.builder()
                .id(po.getId())
                .tenantId(nz(po.getTenantId()))
                .shopId(nz(po.getShopId()))
                .eventId(po.getEventId())
                .aggregateType(po.getAggregateType())
                .aggregateId(nz(po.getAggregateId()))
                .aggregateVersion(nz(po.getAggregateVersion()))
                .eventType(po.getEventType())
                .payload(po.getPayload())
                .status(OutboxStatus.fromCode(po.getStatus()))
                .retryCount(po.getRetryCount() == null ? 0 : po.getRetryCount())
                .nextRetryAt(po.getNextRetryAt())
                .lastError(po.getLastError())
                .createdAt(po.getCreatedAt())
                .publishedAt(po.getPublishedAt())
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
