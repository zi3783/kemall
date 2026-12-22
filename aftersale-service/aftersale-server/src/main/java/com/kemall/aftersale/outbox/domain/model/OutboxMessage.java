package com.kemall.aftersale.outbox.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 事务消息 Outbox（aftersale_db.outbox_message）。
 *
 * <p>售后单业务写入与事件落库在同一本地事务；扫描器到期投递 Kafka，
 * 交易服务等下游按需消费。抢占租约由 {@code locked_until} 承载：
 * 实例崩溃遗留的「发送中」消息在租约到期后由后续轮次接管。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboxMessage {

    /** 事件类型：售后单已申请（10 申请中） */
    public static final String EVENT_AFTERSALE_APPLIED = "AFTERSALE_APPLIED";

    /** 事件类型：售后单审核通过（40 审核通过） */
    public static final String EVENT_AFTERSALE_APPROVED = "AFTERSALE_APPROVED";

    /** 事件类型：售后单审核拒绝（90 已拒绝） */
    public static final String EVENT_AFTERSALE_REJECTED = "AFTERSALE_REJECTED";

    /** 事件类型：退货包裹已寄出（50 退货中） */
    public static final String EVENT_AFTERSALE_RETURN_SHIPPED = "AFTERSALE_RETURN_SHIPPED";

    /** 事件类型：退货包裹已签收（80 退货签收） */
    public static final String EVENT_AFTERSALE_RETURN_SIGNED = "AFTERSALE_RETURN_SIGNED";

    /** 事件类型：验收完成（70 验收中 → 验收结论出具） */
    public static final String EVENT_AFTERSALE_INSPECTED = "AFTERSALE_INSPECTED";

    /** 事件类型：退款单已创建（Trade 退款单受理成功） */
    public static final String EVENT_AFTERSALE_REFUND_CREATED = "AFTERSALE_REFUND_CREATED";

    /** 事件类型：退款成功（退款记录终态成功） */
    public static final String EVENT_AFTERSALE_REFUND_SUCCEEDED = "AFTERSALE_REFUND_SUCCEEDED";

    /** 事件类型：售后单已完成（110 已完成） */
    public static final String EVENT_AFTERSALE_COMPLETED = "AFTERSALE_COMPLETED";

    /** 事件类型：售后单已取消（120 已取消/关闭） */
    public static final String EVENT_AFTERSALE_CANCELLED = "AFTERSALE_CANCELLED";

    /** 聚合类型固定：售后单 */
    public static final String AGGREGATE_AFTERSALE = "AFTERSALE";

    /** 事件 ID 前缀：售后单已申请 */
    public static final String EVENT_ID_PREFIX_APPLIED = "AFTERSALE-APPLIED:";

    /** 事件 ID 前缀：审核通过 */
    public static final String EVENT_ID_PREFIX_APPROVED = "AFTERSALE-APPROVED:";

    /** 事件 ID 前缀：审核拒绝 */
    public static final String EVENT_ID_PREFIX_REJECTED = "AFTERSALE-REJECTED:";

    /** 事件 ID 前缀：退货包裹已寄出 */
    public static final String EVENT_ID_PREFIX_RETURN_SHIPPED = "AFTERSALE-RETURN-SHIPPED:";

    /** 事件 ID 前缀：退货包裹已签收 */
    public static final String EVENT_ID_PREFIX_RETURN_SIGNED = "AFTERSALE-RETURN-SIGNED:";

    /** 事件 ID 前缀：验收完成 */
    public static final String EVENT_ID_PREFIX_INSPECTED = "AFTERSALE-INSPECTED:";

    /** 事件 ID 前缀：退款单已创建 */
    public static final String EVENT_ID_PREFIX_REFUND_CREATED = "AFTERSALE-REFUND-CREATED:";

    /** 事件 ID 前缀：退款成功 */
    public static final String EVENT_ID_PREFIX_REFUND_SUCCEEDED = "AFTERSALE-REFUND-SUCCEEDED:";

    /** 事件 ID 前缀：售后单已完成 */
    public static final String EVENT_ID_PREFIX_COMPLETED = "AFTERSALE-COMPLETED:";

    /** 事件 ID 前缀：售后单已取消 */
    public static final String EVENT_ID_PREFIX_CANCELLED = "AFTERSALE-CANCELLED:";

    private Long id;

    private Long tenantId;

    private Long shopId;

    /** 全局唯一事件 ID（uk_tenant_event_id） */
    private String eventId;

    private String aggregateType;

    private Long aggregateId;

    private String aggregateNo;

    private String eventType;

    private Integer eventVersion;

    /** 事件载荷（JSON 字符串） */
    private String payload;

    private OutboxStatus status;

    private Integer retryCount;

    /** 下次可投递时间 */
    private LocalDateTime nextRetryAt;

    /** 投递抢占租约到期时间（崩溃接管） */
    private LocalDateTime lockedUntil;

    private LocalDateTime publishedAt;

    private String lastError;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 通用事件工厂（nextRetryAt = now，事务提交后下一轮扫描/立即投递即发送）。
     *
     * @param eventType    事件类型常量
     * @param eventId      全局唯一事件 ID（按业务键拼接前缀，uk_tenant_event_id 兜底防重复写入）
     * @param tenantId     租户
     * @param shopId       店铺
     * @param aggregateId  售后聚合根 ID
     * @param aggregateNo  售后单号快照
     * @param payload      事件载荷 JSON
     */
    public static OutboxMessage of(String eventType, String eventId, Long tenantId, Long shopId,
                                   Long aggregateId, String aggregateNo, String payload) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .shopId(shopId)
                .aggregateType(AGGREGATE_AFTERSALE)
                .aggregateId(aggregateId)
                .aggregateNo(aggregateNo)
                .eventType(eventType)
                .eventVersion(1)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
    }
}
