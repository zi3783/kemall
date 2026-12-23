package com.kemall.account.account.application.dto;

/**
 * 冻结结算命令（核销 / 解冻，V1 全额口径：金额取冻结记录金额，不接受传入）。
 *
 * <p>冻结记录按 uk_business_freeze（tenant, shop, account, businessType, businessNo）定位；
 * {@code businessEventNo} 缺省取 {@code businessNo + "-CAPTURE"} / {@code "-RELEASE"}。</p>
 */
public record FreezeSettleCommand(
        long tenantId,
        long shopId,
        long accountId,
        String businessType,
        String businessNo,
        String businessEventNo,
        String remark,
        String idempotencyKey
) {
}
