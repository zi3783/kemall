package com.kemall.pay.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 退款结果。
 */
@Data
public class RefundRpcInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Pay 服务退款单号 */
    private String refundNo;

    /** 关联支付单号 */
    private String paymentNo;

    /** 本次退款金额（分） */
    private Long refundAmount;

    /** 累计已退款金额（分） */
    private Long refundedAmount;

    /**
     * 退款状态（Pay 字典 pay_db.refund.status）：
     * 0待退款 1处理中 2退款成功 3明确失败 4已关闭 5结果未知。
     * 仅 2 视为成功；0/1/5 为结果未知，必须以同一幂等键重放/查询确认，
     * 禁止新建退款；3/4 为明确失败（Pay 侧已释放退款预占）。
     */
    private Integer refundStatus;
}
