package com.kemall.trade.order.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 订单及订单组状态日志（order_status_log，append-only）。
 *
 * <p>只追加、不更新、不删除；无逻辑删除与乐观锁。
 * 组级日志 aggregate_type=2 且 shop_id=0；订单级 aggregate_type=1 且 shop_id&gt;0
 * （DDL chk_status_log_aggregate）。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderStatusLog {

    /** 子订单 */
    public static final int AGGREGATE_ORDER = 1;

    /** 订单组 */
    public static final int AGGREGATE_GROUP = 2;

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Integer aggregateType;

    private Long orderId;

    private Long orderGroupId;

    private Integer fromStatus;

    private Integer toStatus;

    private Long operationId;

    private Integer reasonType;

    private String reason;

    private Integer operatorType;

    private Long operatorId;

    private LocalDateTime createdAt;

    /**
     * 子订单状态日志。
     */
    public static OrderStatusLog forOrder(Long tenantId, Long shopId, Long orderId,
                                          Integer fromStatus, Integer toStatus, Long operationId,
                                          Integer operatorType, Long operatorId, String reason) {
        return OrderStatusLog.builder()
                .tenantId(tenantId)
                .shopId(shopId)
                .aggregateType(AGGREGATE_ORDER)
                .orderId(orderId)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .operationId(operationId)
                .reason(reason)
                .operatorType(operatorType)
                .operatorId(operatorId)
                .build();
    }

    /**
     * 订单组状态日志。
     */
    public static OrderStatusLog forGroup(Long tenantId, Long orderGroupId,
                                          Integer fromStatus, Integer toStatus, Long operationId,
                                          Integer operatorType, Long operatorId, String reason) {
        return OrderStatusLog.builder()
                .tenantId(tenantId)
                .shopId(0L)
                .aggregateType(AGGREGATE_GROUP)
                .orderGroupId(orderGroupId)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .operationId(operationId)
                .reason(reason)
                .operatorType(operatorType)
                .operatorId(operatorId)
                .build();
    }
}
