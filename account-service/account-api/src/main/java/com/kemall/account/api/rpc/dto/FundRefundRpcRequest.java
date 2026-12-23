package com.kemall.account.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 退款入账 RPC 请求（余额退回消费者账户）。
 *
 * <p>仅供 Pay 退款通道确认成功后的同步补偿调用；businessNo = Pay 退款单号，
 * 同一退款单重复调用幂等返回首次结果。</p>
 */
@Data
public class FundRefundRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 幂等键（建议 "REFUND:" + 退款单号） */
    private String requestNo;

    /** 租户 ID（定位键） */
    private Long tenantId;

    /** 账户 ID（原支付冻结成功返回值） */
    private Long accountId;

    /** 退款金额（最小货币单位，恒 &gt; 0） */
    private Long amount;

    /** 币种（须与账户币种一致） */
    private String currency;

    /** 业务单号（= Pay 退款单号；businessEventNo 同取该值，支持多次部分退款） */
    private String businessNo;
}
