package com.kemall.aftersale.outbox.infrastructure.persistence.repository;

import com.kemall.aftersale.outbox.domain.model.OutboxMessage;
import com.kemall.aftersale.outbox.domain.model.OutboxStatus;
import com.kemall.aftersale.outbox.domain.repository.OutboxRepository;
import com.kemall.aftersale.outbox.infrastructure.persistence.entity.OutboxMessagePO;
import com.kemall.aftersale.outbox.infrastructure.persistence.mapper.OutboxMessageMapper;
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
        po.setTenantId(message.getTenantId());
        po.setShopId(message.getShopId());
        po.setEventId(message.getEventId());
        po.setAggregateType(message.getAggregateType());
        po.setAggregateId(message.getAggregateId());
        po.setAggregateNo(message.getAggregateNo());
        po.setEventType(message.getEventType());
        po.setEventVersion(message.getEventVersion());
        po.setPayload(message.getPayload());
        po.setStatus(message.getStatus() == null ? OutboxStatus.PENDING.code() : message.getStatus().code());
        po.setRetryCount(message.getRetryCount());
        po.setNextRetryAt(message.getNextRetryAt());
        outboxMapper.insert(po);
    }

    @Override
    public List<OutboxMessage> scanDueMessages(long lastId, int limit) {
        return outboxMapper.scanDue(lastId, limit).stream().map(this::toDomain).toList();
    }

    @Override
    public int markDispatching(Long id, LocalDateTime leaseUntil) {
        return outboxMapper.markDispatching(id, leaseUntil);
    }

    @Override
    public void markDispatched(Long id, LocalDateTime publishedAt) {
        outboxMapper.markDispatched(id, publishedAt);
    }

    @Override
    public void markRetryOrDead(Long id, int retryCount, LocalDateTime nextRetryAt,
                                boolean dead, String lastError) {
        outboxMapper.markRetryOrDead(id, dead ? OutboxStatus.DEAD.code() : OutboxStatus.RETRY_PENDING.code(),
                retryCount, dead ? null : nextRetryAt, lastError);
    }

    private OutboxMessage toDomain(OutboxMessagePO po) {
        return OutboxMessage.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .eventId(po.getEventId())
                .aggregateType(po.getAggregateType())
                .aggregateId(po.getAggregateId())
                .aggregateNo(po.getAggregateNo())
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
