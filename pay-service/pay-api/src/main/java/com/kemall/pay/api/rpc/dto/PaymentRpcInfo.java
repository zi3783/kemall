package com.kemall.pay.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 支付单信息。
 *
 * <p>{@code paymentStatus} 语义与 trade_db.order_payment_record.payment_status 对齐：
 * 0待支付 1支付中 2成功 3关闭 4失败 5退款中 6部分退款 7已退款。</p>
 */
@Data
public class PaymentRpcInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Pay 服务支付单号 */
    private String paymentNo;

    /** 关联子订单号 */
    private String orderNo;

    /** 应收金额（分） */
    private Long paymentAmount;

    /** 已支付金额（分） */
    private Long paidAmount;

    /** 已退款金额（分） */
    private Long refundedAmount;

    /** 支付状态：0待支付 1支付中 2成功 3关闭 4失败 5退款中 6部分退款 7已退款 */
    private Integer paymentStatus;

    /** 支付成功时间（epoch millis），未支付为 null */
    private Long paidAtMillis;
}
