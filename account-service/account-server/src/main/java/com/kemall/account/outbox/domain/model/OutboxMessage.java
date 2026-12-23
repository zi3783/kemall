package com.kemall.account.outbox.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 事务消息 Outbox（outbox_message）。
 *
 * <p>业务事务与事件写入同库同事务提交，投递由独立任务按
 * {@code status + next_retry_at} 扫描完成；{@code aggregate_version} 为余额变动后的
 * 账户版本，供下游按版本排序与去重。event_id 全局唯一，重复提交由唯一键兜底。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboxMessage {

    /** 聚合类型固定为账户 */
    public static final String AGGREGATE_TYPE_ACCOUNT = "ACCOUNT";

    /** 事件类型：账户已开户 */
    public static final String EVENT_ACCOUNT_OPENED = "ACCOUNT_OPENED";

    /** 事件类型：账户状态变更（冻结/解冻/关闭） */
    public static final String EVENT_ACCOUNT_STATUS_CHANGED = "ACCOUNT_STATUS_CHANGED";

    /** 事件类型：账户余额变更（充值/扣款/冻结/核销/解冻/退款/调整） */
    public static final String EVENT_ACCOUNT_BALANCE_CHANGED = "ACCOUNT_BALANCE_CHANGED";

    /** 事件 ID 前缀：开户 */
    public static final String EVENT_ID_PREFIX_OPENED = "ACCOUNT-OPENED:";

    /** 事件 ID 前缀：状态变更 */
    public static final String EVENT_ID_PREFIX_STATUS_CHANGED = "ACCOUNT-STATUS-CHANGED:";

    /** 事件 ID 前缀：余额变更（事件 ID = 前缀 + 交易号，交易号全局唯一） */
    public static final String EVENT_ID_PREFIX_BALANCE_CHANGED = "ACCOUNT-BALANCE-CHANGED:";

    private Long id;

    private long tenantId;

    private long shopId;

    private String eventId;

    /** 固定 ACCOUNT */
    private String aggregateType;

    private long aggregateId;

    /** 余额变动后的账户版本 */
    private long aggregateVersion;

    private String eventType;

    /** 事件载荷（JSON 字符串） */
    private String payload;

    private OutboxStatus status;

    private int retryCount;

    private LocalDateTime nextRetryAt;

    private String lastError;

    private LocalDateTime createdAt;

    private LocalDateTime publishedAt;

    /**
     * 新建待投递消息（聚合类型固定 ACCOUNT）。
     */
    public static OutboxMessage of(Long id, long tenantId, long shopId, String eventId,
                                   long aggregateId, long aggregateVersion, String eventType,
                                   String payload, LocalDateTime now) {
        return OutboxMessage.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .eventId(eventId)
                .aggregateType(AGGREGATE_TYPE_ACCOUNT)
                .aggregateId(aggregateId)
                .aggregateVersion(aggregateVersion)
                .eventType(eventType)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .createdAt(now)
                .build();
    }

    public boolean isPublished() {
        return status != null && status.isPublished();
    }
}
