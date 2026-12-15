package com.kemall.trace.order.controller.dto;

import com.kemall.trace.order.domain.model.OrderPaymentRecord;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 订单支付/退款记录响应。
 */
@Data
@Builder
public class PaymentRecordResp {

    private String paymentNo;

    private Integer paymentAttemptNo;

    /** 0待支付 1支付中 2成功 3关闭 4失败 5退款中 6部分退款 7已退款 */
    private Integer paymentStatus;

    private Long paymentAmount;

    private Long paidAmount;

    private Long refundedAmount;

    private LocalDateTime paidAt;

    private String lastRefundNo;

    public static PaymentRecordResp from(OrderPaymentRecord record) {
        return PaymentRecordResp.builder()
                .paymentNo(record.getPaymentNo())
                .paymentAttemptNo(record.getPaymentAttemptNo())
                .paymentStatus(record.getPaymentStatus() == null ? null : record.getPaymentStatus().code())
                .paymentAmount(record.getPaymentAmount())
                .paidAmount(record.getPaidAmount())
                .refundedAmount(record.getRefundedAmount())
                .paidAt(record.getPaidAt())
                .lastRefundNo(record.getLastRefundNo())
                .build();
    }
}
