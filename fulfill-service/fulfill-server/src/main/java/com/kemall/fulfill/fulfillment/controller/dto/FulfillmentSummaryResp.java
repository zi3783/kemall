package com.kemall.fulfill.fulfillment.controller.dto;

import com.kemall.fulfill.fulfillment.domain.model.FulfillmentOrder;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 履约单摘要响应（列表用）。
 */
@Data
@Builder
public class FulfillmentSummaryResp {

    private String fulfillmentNo;

    private String orderNo;

    /** 10待履约 20处理中 30部分发货 40全部发货 50部分签收 60已完成 70已取消 */
    private Integer status;

    private Long totalQuantity;

    private Long shippedQuantity;

    private Long pendingQuantity;

    private LocalDateTime createdAt;

    public static FulfillmentSummaryResp from(FulfillmentOrder order) {
        return FulfillmentSummaryResp.builder()
                .fulfillmentNo(order.getFulfillmentNo())
                .orderNo(order.getOrderNo())
                .status(order.getStatus() == null ? null : order.getStatus().code())
                .totalQuantity(order.getTotalQuantity())
                .shippedQuantity(order.getShippedQuantity())
                .pendingQuantity(order.pendingQuantity())
                .createdAt(order.getCreatedAt())
                .build();
    }
}
