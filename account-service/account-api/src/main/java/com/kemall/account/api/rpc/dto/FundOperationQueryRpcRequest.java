package com.kemall.account.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 资金操作结果查询 RPC 请求（按幂等键，只读）。
 *
 * <p>用于写命令 RPC 结果未知后的同身份确认：以<b>原始命令的幂等键</b>查询，
 * 不消耗幂等键，可安全重复调用。</p>
 */
@Data
public class FundOperationQueryRpcRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 租户 ID（定位键） */
    private Long tenantId;

    /** 账户 ID（原始命令使用的账户） */
    private Long accountId;

    /** 操作类型（原始命令的 TransactionType 名称，如 FREEZE / CAPTURE_FROZEN / RELEASE_FROZEN / REFUND_CREDIT） */
    private String operationType;

    /** 幂等键（原始命令的 requestNo） */
    private String requestNo;
}
