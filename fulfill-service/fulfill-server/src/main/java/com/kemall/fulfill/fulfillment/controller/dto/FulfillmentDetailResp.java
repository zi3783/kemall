package com.kemall.fulfill.fulfillment.controller.dto;

import com.kemall.fulfill.fulfillment.domain.model.FulfillmentOrder;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 履约单详情响应（含商品明细与收货地址快照）。
 */
@Data
@Builder
public class FulfillmentDetailResp {

    private String fulfillmentNo;

    private Long orderId;

    private String orderNo;

    /** 10待履约 20处理中 30部分发货 40全部发货 50部分签收 60已完成 70已取消 */
    private Integer status;

    private Long totalQuantity;

    private Long shippedQuantity;

    private Long receivedQuantity;

    private Long cancelledQuantity;

    private Long pendingQuantity;

    private LocalDateTime startedAt;

    private LocalDateTime allShippedAt;

    private LocalDateTime completedAt;

    private String cancelReason;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private FulfillmentReceiverResp receiver;

    private List<FulfillmentItemResp> items;

    /** 已创建的包裹（按创建顺序） */
    private List<ShipmentResp> shipments;

    public static FulfillmentDetailResp from(FulfillmentOrder order) {
        return FulfillmentDetailResp.builder()
                .fulfillmentNo(order.getFulfillmentNo())
                .orderId(order.getOrderId())
                .orderNo(order.getOrderNo())
                .status(order.getStatus() == null ? null : order.getStatus().code())
                .totalQuantity(order.getTotalQuantity())
                .shippedQuantity(order.getShippedQuantity())
                .receivedQuantity(order.getReceivedQuantity())
                .cancelledQuantity(order.getCancelledQuantity())
                .pendingQuantity(order.pendingQuantity())
                .startedAt(order.getStartedAt())
                .allShippedAt(order.getAllShippedAt())
                .completedAt(order.getCompletedAt())
                .cancelReason(order.getCancelReason())
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .receiver(FulfillmentReceiverResp.from(order.getReceiver()))
                .items(order.getItems() == null ? List.of()
                        : order.getItems().stream().map(FulfillmentItemResp::from).toList())
                .build();
    }
}
