package com.kemall.trade.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 退款单创建结果：status 与 Trade 退款单状态一致（2处理中 3成功 4失败）。
 */
@Data
public class AftersaleRefundRpcResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private String orderNo;

    /** Trade 退款业务单号 */
    private String refundNo;

    /** Trade 退款单 ID（售后侧留痕 aftersale_refund_record.trade_refund_order_id，uk） */
    private Long refundOrderId;

    /** 本次退款金额（分） */
    private Long refundAmount;

    /** 订单累计已退金额（分） */
    private Long totalRefundedAmount;

    /** 订单是否已全额退款 */
    private Boolean fullyRefunded;

    /** 退款单状态：2退款处理中 3退款成功 4退款失败 */
    private Integer refundStatus;
}
