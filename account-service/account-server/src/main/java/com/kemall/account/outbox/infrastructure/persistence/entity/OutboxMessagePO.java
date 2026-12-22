package com.kemall.account.outbox.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Outbox 消息持久化对象（outbox_message）。表无 updated_at 列，不继承 BasePO。
 */
@Data
@TableName("outbox_message")
public class OutboxMessagePO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long shopId;

    private String eventId;

    /** 固定 ACCOUNT */
    private String aggregateType;

    private Long aggregateId;

    /** 余额变动后的账户版本 */
    private Long aggregateVersion;

    private String eventType;

    /** 事件载荷（JSON 列） */
    private String payload;

    /** 0待投递 1已投递 2投递失败 */
    private Integer status;

    private Integer retryCount;

    private LocalDateTime nextRetryAt;

    private String lastError;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    private LocalDateTime publishedAt;
}
