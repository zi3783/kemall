package com.kemall.pay.outbox.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 事务消息 Outbox（pay_db.outbox_message）。
 *
 * <p>支付单写入与事件落库在同一本地事务；扫描器到期投递 Kafka，
 * 交易服务消费后回写支付关联记录。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboxMessage {

    /** 事件类型：支付单已创建（创建即关闭时同样投递，status 携带 4） */
    public static final String EVENT_PAYMENT_CREATED = "PAYMENT_CREATED";

    /** 事件类型：支付执行成功（attempt SUCCESS + payment SUCCESS） */
    public static final String EVENT_PAYMENT_SUCCESS = "PAYMENT_SUCCESS";

    /** 事件类型：支付执行明确失败（attempt FAILED） */
    public static final String EVENT_PAYMENT_FAILED = "PAYMENT_FAILED";

    /** 事件类型：退款结果（成功/明确失败；交易侧仅记日志，落库仍靠同步 RPC 返回） */
    public static final String EVENT_REFUND_RESULT = "REFUND_RESULT";

    /** 事件 ID 前缀：支付单已创建 */
    public static final String EVENT_ID_PREFIX_PAYMENT_CREATED = "PAYMENT-CREATED:";

    /** 事件 ID 前缀：支付执行成功 */
    public static final String EVENT_ID_PREFIX_PAYMENT_SUCCESS = "PAYMENT-SUCCESS:";

    /** 事件 ID 前缀：支付执行失败 */
    public static final String EVENT_ID_PREFIX_PAYMENT_FAILED = "PAYMENT-FAILED:";

    /** 事件 ID 前缀：退款结果 */
    public static final String EVENT_ID_PREFIX_REFUND_RESULT = "REFUND-RESULT:";

    public static final String AGGREGATE_PAYMENT = "PAYMENT";

    public static final String AGGREGATE_REFUND = "REFUND";

    private Long id;

    /** 全局唯一事件 ID（uk_event_id） */
    private String eventId;

    private Long tenantId;

    private String aggregateType;

    private Long aggregateId;

    private String aggregateNo;

    private String eventType;

    /** 事件载荷（JSON 字符串） */
    private String payload;

    private OutboxStatus status;

    private Integer retryCount;

    /** 下次可投递时间（到期投递；抢占期间作为租约到期时间，崩溃实例的抢占可被后续轮次接管） */
    private LocalDateTime nextRetryAt;

    private LocalDateTime publishedAt;

    private String lastError;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 支付单创建完成事件（nextRetryAt = now，下一轮扫描即投递）。
     */
    public static OutboxMessage paymentCreated(String eventId, Long tenantId, Long paymentId,
                                              String paymentNo, String payload) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .aggregateType(AGGREGATE_PAYMENT)
                .aggregateId(paymentId)
                .aggregateNo(paymentNo)
                .eventType(EVENT_PAYMENT_CREATED)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
    }

    /**
     * 支付单创建事件 ID（按支付单号唯一，uk_event_id 兜底防重复写入）。
     */
    public static String paymentCreatedEventId(String paymentNo) {
        return EVENT_ID_PREFIX_PAYMENT_CREATED + paymentNo;
    }

    /**
     * 支付执行成功事件（下一轮扫描即投递）。
     */
    public static OutboxMessage paymentSuccess(String eventId, Long tenantId, Long paymentId,
                                               String paymentNo, String payload) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .aggregateType(AGGREGATE_PAYMENT)
                .aggregateId(paymentId)
                .aggregateNo(paymentNo)
                .eventType(EVENT_PAYMENT_SUCCESS)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
    }

    /**
     * 支付执行失败事件（下一轮扫描即投递）。
     */
    public static OutboxMessage paymentFailed(String eventId, Long tenantId, Long paymentId,
                                              String paymentNo, String payload) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .aggregateType(AGGREGATE_PAYMENT)
                .aggregateId(paymentId)
                .aggregateNo(paymentNo)
                .eventType(EVENT_PAYMENT_FAILED)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
    }

    public static String paymentSuccessEventId(String paymentNo, int attemptNo) {
        return EVENT_ID_PREFIX_PAYMENT_SUCCESS + paymentNo + ":" + attemptNo;
    }

    public static String paymentFailedEventId(String paymentNo, int attemptNo) {
        return EVENT_ID_PREFIX_PAYMENT_FAILED + paymentNo + ":" + attemptNo;
    }

    /**
     * 退款结果事件（下一轮扫描或立即投递）。
     */
    public static OutboxMessage refundResult(String eventId, Long tenantId, Long refundId,
                                             String refundNo, String payload) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .aggregateType(AGGREGATE_REFUND)
                .aggregateId(refundId)
                .aggregateNo(refundNo)
                .eventType(EVENT_REFUND_RESULT)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
    }

    public static String refundResultEventId(String refundNo) {
        return EVENT_ID_PREFIX_REFUND_RESULT + refundNo;
    }
}
