package com.kemall.account.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 冻结资金解冻 RPC 请求（V1 全额口径：冻结金额退回可用余额）。
 *
 * <p>字段语义同核销请求；用于支付明确失败后的资金回滚。</p>
 */
@Data
public class FundReleaseRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 幂等键（Pay 侧 attempt requestNo + "-RELEASE"） */
    private String requestNo;

    /** 租户 ID（定位键） */
    private Long tenantId;

    /** 账户 ID（冻结成功返回值） */
    private Long accountId;

    /** 业务类型（须与冻结命令一致） */
    private String businessType;

    /** 业务单号（须与冻结命令一致） */
    private String businessNo;
}
