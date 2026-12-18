package com.kemall.trade.order.controller.dto;

import com.kemall.trade.order.domain.model.TradeOrder;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 订单摘要响应（列表项）。
 */
@Data
@Builder
public class OrderSummaryResp {

    private String orderNo;

    private Long orderGroupId;

    private Long shopId;

    private String currency;

    /** 10待库存 20待支付 30已支付 40履约中 50已完成 60已取消 70已关闭 80取消中 */
    private Integer status;

    private Integer payStatus;

    private Integer fulfillmentStatus;

    private Integer cancelStatus;

    private Integer reservationStatus;

    private Long totalAmount;

    private Long discountAmount;

    private Long payableAmount;

    private Long paidAmount;

    private Long refundedAmount;

    private LocalDateTime paymentDeadline;

    private LocalDateTime createdAt;

    public static OrderSummaryResp from(TradeOrder order) {
        return OrderSummaryResp.builder()
                .orderNo(order.getOrderNo())
                .orderGroupId(order.getOrderGroupId())
                .shopId(order.getShopId())
                .currency(order.getCurrency())
                .status(order.getStatus() == null ? null : order.getStatus().code())
                .payStatus(order.getPayStatus() == null ? null : order.getPayStatus().code())
                .fulfillmentStatus(order.getFulfillmentStatus() == null
                        ? null : order.getFulfillmentStatus().code())
                .cancelStatus(order.getCancelStatus() == null ? null : order.getCancelStatus().code())
                .reservationStatus(order.getReservationStatus() == null
                        ? null : order.getReservationStatus().code())
                .totalAmount(order.getAmount() == null ? null : order.getAmount().totalAmount())
                .discountAmount(order.getAmount() == null ? null : order.getAmount().discountAmount())
                .payableAmount(order.getAmount() == null ? null : order.getAmount().payableAmount())
                .paidAmount(order.getAmount() == null ? null : order.getAmount().paidAmount())
                .refundedAmount(order.getAmount() == null ? null : order.getAmount().refundedAmount())
                .paymentDeadline(order.getPaymentDeadline())
                .createdAt(order.getCreatedAt())
                .build();
    }
}
