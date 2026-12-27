package com.kemall.trade.outbox.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 事务消息 Outbox（outbox_message）。
 *
 * <p>与业务写入同一本地事务落库；扫描器到期投递（next_retry_at 兼作
 * "到期不早于"时间，延时由扫描侧承担，Kafka 无原生延时消息）。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboxMessage {

    /** 事件类型：创建支付单（确认预占后立即投递，pay-service 消费） */
    public static final String EVENT_ORDER_PAYMENT_CREATE = "ORDER_PAYMENT_CREATE";

    /** 事件类型：订单支付超时（到期自动取消） */
    public static final String EVENT_ORDER_PAYMENT_TIMEOUT = "ORDER_PAYMENT_TIMEOUT";

    /** 事件类型：订单已支付（支付成功入账后发布，履约服务消费创建履约单） */
    public static final String EVENT_ORDER_PAID = "ORDER_PAID";

    /** 事件类型：退款请求（退款受理后投递，pay-service 消费执行退款；结果经 REFUND_RESULT 事件回传） */
    public static final String EVENT_REFUND_REQUESTED = "REFUND_REQUESTED";

    /** 事件类型：退款单状态变化（ aftersale-service 消费，推进售后退款进度） */
    public static final String EVENT_REFUND_STATUS_CHANGED = "REFUND_STATUS_CHANGED";

    /** 事件类型：订单取消/关闭（marketing-service 消费，释放营销权益锁定） */
    public static final String EVENT_ORDER_CANCELLED = "ORDER_CANCELLED";

    /** 事件 ID 前缀：创建支付单 */
    public static final String EVENT_ID_PREFIX_PAYMENT_CREATE = "PAYMENT-CREATE:";

    /** 事件 ID 前缀：支付超时 */
    public static final String EVENT_ID_PREFIX_TIMEOUT = "TIMEOUT:";

    /** 事件 ID 前缀：订单已支付 */
    public static final String EVENT_ID_PREFIX_ORDER_PAID = "ORDER-PAID:";

    /** 事件 ID 前缀：退款请求 */
    public static final String EVENT_ID_PREFIX_REFUND_REQUEST = "REFUND-REQUEST:";

    /** 事件 ID 前缀：退款状态变化 */
    public static final String EVENT_ID_PREFIX_REFUND_STATUS = "REFUND-STATUS:";

    /** 事件 ID 前缀：订单取消/关闭 */
    public static final String EVENT_ID_PREFIX_ORDER_CANCELLED = "ORDER-CANCELLED:";

    public static final String AGGREGATE_ORDER = "ORDER";

    public static final String AGGREGATE_ORDER_GROUP = "ORDER_GROUP";

    /** 聚合类型：退款单（DDL chk_outbox_aggregate 已扩展） */
    public static final String AGGREGATE_REFUND = "REFUND";

    private Long id;

    /** 全局唯一事件 ID（幂等键，uk_outbox_event_id） */
    private String eventId;

    private Long tenantId;

    private Long shopId;

    private String aggregateType;

    private Long aggregateId;

    private String eventType;

    private Integer eventVersion;

    /** 事件载荷（JSON 字符串） */
    private String payload;

    private OutboxStatus status;

    private Integer retryCount;

    /** 下次可投递时间（延时事件的到期时间） */
    private LocalDateTime nextRetryAt;

    private LocalDateTime lockedUntil;

    private LocalDateTime publishedAt;

    private String lastError;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 创建支付单事件（Confirm 阶段调用）：nextRetryAt = now，下一轮扫描即投递，
     * 由 pay-service 消费并创建支付单。
     */
    public static OutboxMessage paymentCreate(String eventId, Long tenantId, Long shopId,
                                              Long orderId, String payload) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .shopId(shopId)
                .aggregateType(AGGREGATE_ORDER)
                .aggregateId(orderId)
                .eventType(EVENT_ORDER_PAYMENT_CREATE)
                .eventVersion(1)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
    }

    /**
     * 创建订单支付超时事件（Confirm 阶段调用）：
     * nextRetryAt = paymentDeadline，到期后由扫描器投递 Kafka。
     */
    public static OutboxMessage paymentTimeout(String eventId, Long tenantId, Long shopId,
                                               Long orderId, String payload, LocalDateTime paymentDeadline) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .shopId(shopId)
                .aggregateType(AGGREGATE_ORDER)
                .aggregateId(orderId)
                .eventType(EVENT_ORDER_PAYMENT_TIMEOUT)
                .eventVersion(1)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(paymentDeadline)
                .build();
    }

    /**
     * 创建支付单事件 ID（按订单号唯一，uk_outbox_event_id 兜底防重复写入）。
     */
    public static String paymentCreateEventId(String orderNo) {
        return EVENT_ID_PREFIX_PAYMENT_CREATE + orderNo;
    }

    /**
     * 支付超时事件 ID（按订单号唯一）。
     */
    public static String paymentTimeoutEventId(String orderNo) {
        return EVENT_ID_PREFIX_TIMEOUT + orderNo;
    }

    /**
     * 订单已支付事件（支付成功入账同一事务写入）：nextRetryAt = now，立即投递。
     */
    public static OutboxMessage orderPaid(String eventId, Long tenantId, Long shopId,
                                          Long orderId, String payload) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .shopId(shopId)
                .aggregateType(AGGREGATE_ORDER)
                .aggregateId(orderId)
                .eventType(EVENT_ORDER_PAID)
                .eventVersion(1)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
    }

    /**
     * 订单已支付事件 ID（按订单号唯一，uk_outbox_event_id 兜底重复消费）。
     */
    public static String orderPaidEventId(String orderNo) {
        return EVENT_ID_PREFIX_ORDER_PAID + orderNo;
    }

    /**
     * 退款请求事件（退款单建单同一事务写入）：nextRetryAt = now，立即投递。
     *
     * <p>pay-service 消费后执行退款（幂等键 REFUND:{tradeRefundOrderId}），
     * 退款结果经 {@code pay-order-refund-result} 事件回传本服务落库。</p>
     */
    public static OutboxMessage refundRequested(String eventId, Long tenantId, Long shopId,
                                                Long refundOrderId, String payload) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .shopId(shopId)
                .aggregateType(AGGREGATE_REFUND)
                .aggregateId(refundOrderId)
                .eventType(EVENT_REFUND_REQUESTED)
                .eventVersion(1)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
    }

    /**
     * 退款请求事件 ID（按退款单号唯一：一张退款单只发一次退款请求）。
     */
    public static String refundRequestedEventId(String refundNo) {
        return EVENT_ID_PREFIX_REFUND_REQUEST + refundNo;
    }

    /**
     * 退款状态变化事件（退款单终态迁移同一事务写入）：nextRetryAt = now，立即投递。
     */
    public static OutboxMessage refundStatusChanged(String eventId, Long tenantId, Long shopId,
                                                    Long refundOrderId, String payload) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .shopId(shopId)
                .aggregateType(AGGREGATE_REFUND)
                .aggregateId(refundOrderId)
                .eventType(EVENT_REFUND_STATUS_CHANGED)
                .eventVersion(1)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
    }

    /**
     * 退款状态变化事件 ID（按退款单号 + 目标状态唯一：一张退款单每个状态只发一次）。
     */
    public static String refundStatusChangedEventId(String refundNo, int refundStatus) {
        return EVENT_ID_PREFIX_REFUND_STATUS + refundNo + ":" + refundStatus;
    }

    /**
     * 订单取消/关闭事件（终态迁移同一事务写入）：nextRetryAt = now，立即投递。
     *
     * <p>marketing-service 消费后释放该订单已锁定的营销权益（优惠券锁定、活动占用）。</p>
     */
    public static OutboxMessage orderCancelled(String eventId, Long tenantId, Long shopId,
                                               Long orderId, String payload) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .shopId(shopId)
                .aggregateType(AGGREGATE_ORDER)
                .aggregateId(orderId)
                .eventType(EVENT_ORDER_CANCELLED)
                .eventVersion(1)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
    }

    /**
     * 订单取消事件 ID（按订单号唯一：一个订单只发一次取消事件）。
     */
    public static String orderCancelledEventId(String orderNo) {
        return EVENT_ID_PREFIX_ORDER_CANCELLED + orderNo;
    }
}
