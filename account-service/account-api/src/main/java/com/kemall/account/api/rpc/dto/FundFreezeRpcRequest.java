package com.kemall.account.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 余额冻结 RPC 请求。
 *
 * <p>账户由 Provider 按调用方令牌 userId 定位（消费者用户账户），因此不传 accountId；
 * tenantId 仅作定位键，归属由 Provider 强校验保证。</p>
 */
@Data
public class FundFreezeRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 幂等键（Pay 侧 attempt requestNo，重试保持不变） */
    private String requestNo;

    /** 租户 ID（定位键，不可信，归属以令牌与账户本体为准） */
    private Long tenantId;

    /** 币种（须与账户币种一致，ISO 4217） */
    private String currency;

    /** 冻结金额（最小货币单位，恒 &gt; 0） */
    private Long amount;

    /** 业务类型（余额支付固定 PAYMENT） */
    private String businessType;

    /** 业务单号（余额支付 = Pay 支付单号 + "#" + 执行序号，同业务单唯一在途冻结） */
    private String businessNo;
}
