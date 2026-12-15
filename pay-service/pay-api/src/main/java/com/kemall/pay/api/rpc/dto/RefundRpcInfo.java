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
     * 退款状态：0处理中 1成功 2失败。
     * 处理中/未知结果必须以同一幂等键重放查询，禁止新建退款。
     */
    private Integer refundStatus;
}
