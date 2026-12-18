package com.kemall.trade.order.controller.dto;

import com.kemall.trade.ordergroup.domain.model.TradeOrderGroup;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 订单组响应。
 */
@Data
@Builder
public class OrderGroupResp {

    private String groupNo;

    private String currency;

    /** 10创建中 20待支付 30部分支付 40已支付 50关闭 60取消中 70已取消 80部分取消 */
    private Integer status;

    private Integer payStatus;

    private Integer cancelStatus;

    private Integer orderCount;

    private Long totalAmount;

    private Long discountAmount;

    private Long payableAmount;

    private Long paidAmount;

    private Long refundedAmount;

    private LocalDateTime createdAt;

    public static OrderGroupResp from(TradeOrderGroup group) {
        return OrderGroupResp.builder()
                .groupNo(group.getGroupNo())
                .currency(group.getCurrency())
                .status(group.getStatus() == null ? null : group.getStatus().code())
                .payStatus(group.getPayStatus() == null ? null : group.getPayStatus().code())
                .cancelStatus(group.getCancelStatus() == null ? null : group.getCancelStatus().code())
                .orderCount(group.getOrderCount())
                .totalAmount(group.getAmount() == null ? null : group.getAmount().totalAmount())
                .discountAmount(group.getAmount() == null ? null : group.getAmount().discountAmount())
                .payableAmount(group.getAmount() == null ? null : group.getAmount().payableAmount())
                .paidAmount(group.getAmount() == null ? null : group.getAmount().paidAmount())
                .refundedAmount(group.getAmount() == null ? null : group.getAmount().refundedAmount())
                .createdAt(group.getCreatedAt())
                .build();
    }
}
