package com.kemall.trade.order.controller.dto;

import com.kemall.trade.order.domain.model.TradeOrder;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 订单详情响应（含商品明细、支付与退款信息）。
 */
@Data
@Builder
public class OrderDetailResp {

    private OrderSummaryResp summary;

    private List<OrderItemResp> items;

    private List<PaymentRecordResp> payments;

    private LocalDateTime cancelRequestedAt;

    private LocalDateTime cancelCompletedAt;

    private String cancelReason;

    public static OrderDetailResp from(TradeOrder order) {
        List<OrderItemResp> items = order.getItems() == null ? List.of()
                : order.getItems().stream().map(OrderItemResp::from).toList();
        List<PaymentRecordResp> payments = order.getPaymentRecords() == null ? List.of()
                : order.getPaymentRecords().stream().map(PaymentRecordResp::from).toList();
        return OrderDetailResp.builder()
                .summary(OrderSummaryResp.from(order))
                .items(items)
                .payments(payments)
                .cancelRequestedAt(order.getCancelRequestedAt())
                .cancelCompletedAt(order.getCancelCompletedAt())
                .cancelReason(order.getCancelReason())
                .build();
    }
}
