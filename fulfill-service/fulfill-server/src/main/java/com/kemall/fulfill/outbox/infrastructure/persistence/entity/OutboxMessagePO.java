package com.kemall.fulfill.outbox.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 事务消息 Outbox 持久化对象（outbox_message）。无 deleted 列，不启用逻辑删除。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("outbox_message")
public class OutboxMessagePO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private String eventId;

    /** FULFILLMENT_ORDER 或 SHIPMENT */
    private String aggregateType;

    private Long aggregateId;

    private String aggregateNo;

    private String eventType;

    private Integer eventVersion;

    private String payload;

    /** 0待发送 1发送中 2已发送 3发送失败待重试 4死信 */
    private Integer status;

    private Integer retryCount;

    private LocalDateTime nextRetryAt;

    /** 投递抢占租约到期时间（崩溃接管） */
    private LocalDateTime lockedUntil;

    private LocalDateTime publishedAt;

    private String lastError;
}
