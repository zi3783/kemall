package com.kemall.pay.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 支付单信息。
 *
 * <p>{@code paymentStatus} 为 Pay 侧字典（pay_db.payment.status）：
 * 0待支付 1处理中 2支付成功 3支付失败 4已关闭 5部分退款 6全额退款。
 * 注意与 Trade 侧 order_payment_record.payment_status（0-7）不同，
 * Trade 投影时必须做映射：2成功→2、4已关闭→3、5部分退款→6、6全额退款→7。</p>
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

    /** 退款处理中金额（分），Pay 侧退款预占 */
    private Long refundingAmount;

    /** 已退款金额（分） */
    private Long refundedAmount;

    /** 支付状态（Pay 字典）：0待支付 1处理中 2支付成功 3支付失败 4已关闭 5部分退款 6全额退款 */
    private Integer paymentStatus;

    /** 支付成功时间（epoch millis），未支付为 null */
    private Long paidAtMillis;
}
