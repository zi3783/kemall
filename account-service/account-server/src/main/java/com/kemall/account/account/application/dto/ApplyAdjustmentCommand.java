package com.kemall.account.account.application.dto;

/**
 * 人工调账申请命令。
 *
 * <p>申请仅建单不产生资金变动；金额为账户币种最小货币单位，恒 &gt; 0。</p>
 */
public record ApplyAdjustmentCommand(
        long tenantId,
        long shopId,
        long accountId,
        /** 调整方向：1 调增 2 调减 */
        int adjustmentType,
        long amount,
        String reasonCode,
        String reasonDesc,
        /** 申请人（令牌当前用户） */
        long applicantId
) {
}
