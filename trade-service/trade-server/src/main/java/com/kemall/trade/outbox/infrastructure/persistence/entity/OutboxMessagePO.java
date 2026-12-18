package com.kemall.trade.outbox.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * Outbox PO（outbox_message）。技术表：无 deleted、无 version。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("outbox_message")
public class OutboxMessagePO extends BasePO {

    private String eventId;

    private Long tenantId;

    private Long shopId;

    private String aggregateType;

    private Long aggregateId;

    private String eventType;

    private Integer eventVersion;

    private String payload;

    private Integer status;

    private Integer retryCount;

    private LocalDateTime nextRetryAt;

    private LocalDateTime lockedUntil;

    private LocalDateTime publishedAt;

    private String lastError;
}
