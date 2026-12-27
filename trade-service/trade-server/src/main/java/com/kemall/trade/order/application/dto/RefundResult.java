package com.kemall.trade.order.application.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 退款结果。
 */
@Data
@Builder
public class RefundResult {

    private String orderNo;

    private String refundNo;

    /** Trade 退款单 ID（售后侧留痕 aftersale_refund_record.trade_refund_order_id） */
    private Long refundOrderId;

    /** 本次退款金额（分） */
    private long refundAmount;

    /** 累计已退金额（分） */
    private long totalRefundedAmount;

    /** 是否已退满（退满后退款成功事件到达时订单自动进入 60 已取消） */
    private boolean fullyRefunded;

    /** 退款单状态码（2 退款处理中 / 3 退款成功 / 4 退款失败；异步受理后首次返回 2） */
    private Integer refundStatus;

    /** 订单最终状态码 */
    private Integer status;
}
