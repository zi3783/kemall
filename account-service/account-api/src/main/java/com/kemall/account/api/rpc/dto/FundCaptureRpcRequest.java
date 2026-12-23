package com.kemall.account.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 冻结资金核销 RPC 请求（V1 全额口径：金额取冻结记录金额）。
 *
 * <p>accountId 来自冻结成功返回值（Pay 侧持久化后回传）；即便被篡改，
 * Provider 也会按令牌 userId 强校验归属，不符一律按账户不存在处理。</p>
 */
@Data
public class FundCaptureRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 幂等键（Pay 侧 attempt requestNo + "-CAPTURE"） */
    private String requestNo;

    /** 租户 ID（定位键） */
    private Long tenantId;

    /** 账户 ID（冻结成功返回值） */
    private Long accountId;

    /** 业务类型（须与冻结命令一致，余额支付固定 PAYMENT） */
    private String businessType;

    /** 业务单号（须与冻结命令一致） */
    private String businessNo;
}
