package com.kemall.fulfill.outbox.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 事务消息 Outbox（fulfill_db.outbox_message）。
 *
 * <p>履约单/发货单写入与事件落库在同一本地事务；扫描器到期投递 Kafka，
 * 交易服务等下游消费后推进自己的履约进度。抢占租约由 {@code locked_until} 承载：
 * 实例崩溃遗留的「发送中」消息在租约到期后由后续轮次接管。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboxMessage {

    /** 事件类型：履约单已创建 */
    public static final String EVENT_FULFILLMENT_CREATED = "FULFILLMENT_CREATED";

    /** 事件类型：包裹已创建（未提供运单号，包裹处于 20 待发货） */
    public static final String EVENT_SHIPMENT_CREATED = "SHIPMENT_CREATED";

    /** 事件类型：履约单已发货（包裹带运单号创建，交易服务据此推进履约进度） */
    public static final String EVENT_FULFILLMENT_SHIPPED = "FULFILLMENT_SHIPPED";

    /** 事件类型：履约单已完成（全部应履约数量已签收） */
    public static final String EVENT_FULFILLMENT_COMPLETED = "FULFILLMENT_COMPLETED";

    /** 聚合类型：履约单 */
    public static final String AGGREGATE_FULFILLMENT_ORDER = "FULFILLMENT_ORDER";

    /** 聚合类型：包裹 */
    public static final String AGGREGATE_SHIPMENT = "SHIPMENT";

    /** 事件 ID 前缀：履约单已创建 */
    public static final String EVENT_ID_PREFIX_FULFILLMENT_CREATED = "FULFILLMENT-CREATED:";

    /** 事件 ID 前缀：包裹已创建 */
    public static final String EVENT_ID_PREFIX_SHIPMENT_CREATED = "SHIPMENT-CREATED:";

    /** 事件 ID 前缀：履约单已发货 */
    public static final String EVENT_ID_PREFIX_FULFILLMENT_SHIPPED = "FULFILLMENT-SHIPPED:";

    /** 事件 ID 前缀：履约单已完成 */
    public static final String EVENT_ID_PREFIX_FULFILLMENT_COMPLETED = "FULFILLMENT-COMPLETED:";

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
     * 履约单已创建事件（nextRetryAt = now，下一轮扫描即投递）。
     */
    public static OutboxMessage fulfillmentCreated(String eventId, Long tenantId, Long shopId,
                                                   Long fulfillmentOrderId, String fulfillmentNo, String payload) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .shopId(shopId)
                .aggregateType(AGGREGATE_FULFILLMENT_ORDER)
                .aggregateId(fulfillmentOrderId)
                .aggregateNo(fulfillmentNo)
                .eventType(EVENT_FULFILLMENT_CREATED)
                .eventVersion(1)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
    }

    /**
     * 履约单已创建事件 ID（按履约单号唯一，uk_tenant_event_id 兜底防重复写入）。
     */
    public static String fulfillmentCreatedEventId(String fulfillmentNo) {
        return EVENT_ID_PREFIX_FULFILLMENT_CREATED + fulfillmentNo;
    }

    /**
     * 包裹已创建事件（20 待发货，尚无运单号）。
     */
    public static OutboxMessage shipmentCreated(String eventId, Long tenantId, Long shopId,
                                                Long shipmentId, String shipmentNo, String payload) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .shopId(shopId)
                .aggregateType(AGGREGATE_SHIPMENT)
                .aggregateId(shipmentId)
                .aggregateNo(shipmentNo)
                .eventType(EVENT_SHIPMENT_CREATED)
                .eventVersion(1)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
    }

    public static String shipmentCreatedEventId(String shipmentNo) {
        return EVENT_ID_PREFIX_SHIPMENT_CREATED + shipmentNo;
    }

    /**
     * 履约单已发货事件（包裹带运单号创建；按包裹维度唯一）。
     */
    public static OutboxMessage fulfillmentShipped(String eventId, Long tenantId, Long shopId,
                                                   Long fulfillmentOrderId, String fulfillmentNo, String payload) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .shopId(shopId)
                .aggregateType(AGGREGATE_FULFILLMENT_ORDER)
                .aggregateId(fulfillmentOrderId)
                .aggregateNo(fulfillmentNo)
                .eventType(EVENT_FULFILLMENT_SHIPPED)
                .eventVersion(1)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
    }

    public static String fulfillmentShippedEventId(String fulfillmentNo, String shipmentNo) {
        return EVENT_ID_PREFIX_FULFILLMENT_SHIPPED + fulfillmentNo + ":" + shipmentNo;
    }

    /**
     * 履约单已完成事件（按履约单唯一：一张履约单只会完成一次）。
     */
    public static OutboxMessage fulfillmentCompleted(String eventId, Long tenantId, Long shopId,
                                                     Long fulfillmentOrderId, String fulfillmentNo,
                                                     String payload) {
        return OutboxMessage.builder()
                .eventId(eventId)
                .tenantId(tenantId)
                .shopId(shopId)
                .aggregateType(AGGREGATE_FULFILLMENT_ORDER)
                .aggregateId(fulfillmentOrderId)
                .aggregateNo(fulfillmentNo)
                .eventType(EVENT_FULFILLMENT_COMPLETED)
                .eventVersion(1)
                .payload(payload)
                .status(OutboxStatus.PENDING)
                .retryCount(0)
                .nextRetryAt(LocalDateTime.now())
                .build();
    }

    public static String fulfillmentCompletedEventId(String fulfillmentNo) {
        return EVENT_ID_PREFIX_FULFILLMENT_COMPLETED + fulfillmentNo;
    }
}
