package com.kemall.trade.outbox.infrastructure.persistence.repository;

import com.kemall.trade.outbox.domain.model.OutboxMessage;
import com.kemall.trade.outbox.domain.model.OutboxStatus;
import com.kemall.trade.outbox.domain.repository.OutboxRepository;
import com.kemall.trade.outbox.infrastructure.persistence.entity.OutboxMessagePO;
import com.kemall.trade.outbox.infrastructure.persistence.mapper.OutboxMessageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Outbox 仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class OutboxRepositoryImpl implements OutboxRepository {

    private final OutboxMessageMapper outboxMapper;

    @Override
    public void save(OutboxMessage message) {
        OutboxMessagePO po = new OutboxMessagePO();
        po.setId(message.getId());
        po.setEventId(message.getEventId());
        po.setTenantId(message.getTenantId());
        po.setShopId(message.getShopId());
        po.setAggregateType(message.getAggregateType());
        po.setAggregateId(message.getAggregateId());
        po.setEventType(message.getEventType());
        po.setEventVersion(message.getEventVersion());
        po.setPayload(message.getPayload());
        po.setStatus(message.getStatus() == null ? 0 : message.getStatus().code());
        po.setRetryCount(message.getRetryCount());
        po.setNextRetryAt(message.getNextRetryAt());
        outboxMapper.insert(po);
    }

    @Override
    public List<OutboxMessage> scanDueMessages(long lastId, int limit) {
        return outboxMapper.scanDue(lastId, limit).stream().map(this::toDomain).toList();
    }

    @Override
    public int markDispatching(Long id, LocalDateTime lockedUntil) {
        return outboxMapper.markDispatching(id, lockedUntil);
    }

    @Override
    public void markDispatched(Long id, LocalDateTime publishedAt) {
        outboxMapper.markDispatched(id, publishedAt);
    }

    @Override
    public void markRetryOrDead(Long id, int retryCount, LocalDateTime nextRetryAt,
                                boolean dead, String lastError) {
        outboxMapper.markRetryOrDead(id, dead ? OutboxStatus.DEAD.code() : OutboxStatus.RETRY_PENDING.code(),
                retryCount, nextRetryAt, lastError);
    }

    private OutboxMessage toDomain(OutboxMessagePO po) {
        return OutboxMessage.builder()
                .id(po.getId())
                .eventId(po.getEventId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .aggregateType(po.getAggregateType())
                .aggregateId(po.getAggregateId())
                .eventType(po.getEventType())
                .eventVersion(po.getEventVersion())
                .payload(po.getPayload())
                .status(OutboxStatus.fromCode(po.getStatus()))
                .retryCount(po.getRetryCount())
                .nextRetryAt(po.getNextRetryAt())
                .lockedUntil(po.getLockedUntil())
                .publishedAt(po.getPublishedAt())
                .lastError(po.getLastError())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
