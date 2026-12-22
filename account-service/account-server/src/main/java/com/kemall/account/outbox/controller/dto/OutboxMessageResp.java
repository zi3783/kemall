package com.kemall.account.outbox.controller.dto;

import com.kemall.account.outbox.domain.model.OutboxMessage;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * Outbox 消息视图（排查用）。
 */
public record OutboxMessageResp(

        @Schema(description = "消息 ID")
        Long id,

        @Schema(description = "全局事件 ID")
        String eventId,

        @Schema(description = "租户 ID")
        long tenantId,

        @Schema(description = "店铺 ID")
        long shopId,

        @Schema(description = "聚合类型（固定 ACCOUNT）")
        String aggregateType,

        @Schema(description = "账户 ID")
        long aggregateId,

        @Schema(description = "事件对应的账户版本")
        long aggregateVersion,

        @Schema(description = "事件类型")
        String eventType,

        @Schema(description = "事件载荷（JSON）")
        String payload,

        @Schema(description = "状态：0待投递 1已投递 2投递失败")
        int status,

        @Schema(description = "已重试次数")
        int retryCount,

        @Schema(description = "下次重试时间")
        LocalDateTime nextRetryAt,

        @Schema(description = "最近一次错误")
        String lastError,

        @Schema(description = "创建时间")
        LocalDateTime createdAt,

        @Schema(description = "投递成功时间")
        LocalDateTime publishedAt
) {

    public static OutboxMessageResp from(OutboxMessage message) {
        return new OutboxMessageResp(message.getId(), message.getEventId(), message.getTenantId(),
                message.getShopId(), message.getAggregateType(), message.getAggregateId(),
                message.getAggregateVersion(), message.getEventType(), message.getPayload(),
                message.getStatus().code(), message.getRetryCount(), message.getNextRetryAt(),
                message.getLastError(), message.getCreatedAt(), message.getPublishedAt());
    }
}
