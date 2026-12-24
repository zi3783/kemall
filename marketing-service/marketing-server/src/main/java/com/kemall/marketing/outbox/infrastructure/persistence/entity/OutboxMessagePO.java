package com.kemall.marketing.outbox.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * Outbox 消息持久化对象（outbox_message）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("outbox_message")
public class OutboxMessagePO extends BasePO {

    private static final long serialVersionUID = 1L;

    private String eventId;

    private Long tenantId;

    private Long shopId;

    private String aggregateType;

    private Long aggregateId;

    private String eventType;

    /** 事件载荷（JSON 列） */
    private String payload;

    /** 0待发送 1已发送 2发送失败 */
    private Integer status;

    private Integer retryCount;

    private LocalDateTime nextRetryAt;

    private String lockedBy;

    private LocalDateTime lockedUntil;

    private LocalDateTime publishedAt;

    private String lastError;
}
