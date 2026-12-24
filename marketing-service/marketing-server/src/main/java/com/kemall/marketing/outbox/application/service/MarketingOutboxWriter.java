package com.kemall.marketing.outbox.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;
import com.kemall.marketing.outbox.domain.model.OutboxStatus;
import com.kemall.marketing.outbox.infrastructure.persistence.entity.OutboxMessagePO;
import com.kemall.marketing.outbox.infrastructure.persistence.mapper.OutboxMessageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 营销事件 Outbox 写入器。
 *
 * <p>必须与业务写库处于同一本地事务（调用方 @Transactional 内调用），
 * 保证「业务落库 ⇔ 事件落库」的原子性。投递能力由后续 Outbox 阶段接入。</p>
 */
@Component
@RequiredArgsConstructor
public class MarketingOutboxWriter {

    private final OutboxMessageMapper outboxMessageMapper;

    private final ObjectMapper objectMapper;

    /**
     * 写入一条营销事件。
     *
     * @param eventType     事件类型（见 {@link com.kemall.marketing.outbox.domain.model.MarketingEventTypes}）
     * @param eventId       全局唯一事件 ID
     * @param aggregateType 聚合根类型
     * @param aggregateId   聚合根 ID
     * @param payload       事件载荷（序列化为 JSON）
     */
    public void write(String eventType, String eventId, long tenantId, long shopId,
                      String aggregateType, long aggregateId, Object payload) {
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new MarketingBusinessException(MarketingErrorCode.OUTBOX_PAYLOAD_INVALID,
                    Map.of("eventType", eventType, "eventId", eventId), e);
        }
        OutboxMessagePO po = new OutboxMessagePO();
        po.setId(IdWorker.getId());
        po.setEventId(eventId);
        po.setTenantId(tenantId);
        po.setShopId(shopId);
        po.setAggregateType(aggregateType);
        po.setAggregateId(aggregateId);
        po.setEventType(eventType);
        po.setPayload(json);
        po.setStatus(OutboxStatus.PENDING.code());
        po.setRetryCount(0);
        outboxMessageMapper.insert(po);
    }
}
