package com.kemall.account.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 资金命令 RPC 结果。
 *
 * <p>结果语义三态由调用方判别：</p>
 * <ul>
 *   <li>{@code success=true} — 命令成功，携带账户快照与交易/冻结号；</li>
 *   <li>{@code success=false} — 业务明确失败（errorCode 为 53000 段业务码），
 *       可安全放弃或换新业务单重试，<b>不得</b>以同一幂等键换参重发；</li>
 *   <li>Dubbo 调用抛异常（超时/网络）— 结果<b>未知</b>，本对象缺位；
 *       调用方须以同一 requestNo 重试或经 queryOperation 查询确认。</li>
 * </ul>
 */
@Data
public class FundRpcResult implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 命令是否成功 */
    private boolean success;

    /** 失败错误码（53000 段业务码字符串，success=false 时必填） */
    private String errorCode;

    /** 失败错误信息（success=false 时必填） */
    private String errorMessage;

    /** 账户 ID（余额支付的退款目标账户凭此回传链路留存） */
    private Long accountId;

    /** 账户号 */
    private String accountNo;

    /** 冻结号（仅冻结命令返回） */
    private String freezeNo;

    /** 交易号（成功命令对应的资金交易流水号） */
    private String transactionNo;

    /** 变动后可用余额（最小货币单位） */
    private Long availableBalance;

    /** 变动后冻结余额（最小货币单位） */
    private Long frozenBalance;

    /** 变动后总余额（最小货币单位） */
    private Long totalBalance;

    /** 变动后账户版本号（乐观锁） */
    private Long version;

    /**
     * 成功结果骨架（账户快照字段由实现方按 FundCommandResp 填充）。
     */
    public static FundRpcResult success() {
        FundRpcResult r = new FundRpcResult();
        r.success = true;
        return r;
    }

    /**
     * 业务明确失败（errorCode = 53000 段业务码）。
     */
    public static FundRpcResult failed(String errorCode, String errorMessage) {
        FundRpcResult r = new FundRpcResult();
        r.success = false;
        r.errorCode = errorCode;
        r.errorMessage = errorMessage;
        return r;
    }
}
