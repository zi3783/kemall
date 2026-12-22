package com.kemall.account.account.controller.dto;

import com.kemall.account.account.domain.model.AccountLedger;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * 账本明细视图（account_ledger，只追加不可变）。
 */
public record AccountLedgerResp(

        @Schema(description = "账本 ID")
        Long ledgerId,

        @Schema(description = "交易 ID")
        long transactionId,

        @Schema(description = "交易号")
        String transactionNo,

        @Schema(description = "交易内账本序号")
        int sequenceNo,

        @Schema(description = "交易类型")
        int transactionType,

        @Schema(description = "可用余额增量（正增负减）")
        long availableDelta,

        @Schema(description = "冻结余额增量（正增负减）")
        long frozenDelta,

        @Schema(description = "总额增量 = 可用增量 + 冻结增量")
        long totalDelta,

        @Schema(description = "变动后可用余额")
        long availableBalance,

        @Schema(description = "变动后冻结余额")
        long frozenBalance,

        @Schema(description = "变动后总余额")
        long totalBalance,

        @Schema(description = "币种")
        String currency,

        @Schema(description = "业务类型")
        String businessType,

        @Schema(description = "业务单号")
        String businessNo,

        @Schema(description = "备注")
        String remark,

        @Schema(description = "记账时间")
        LocalDateTime createdAt
) {

    public static AccountLedgerResp from(AccountLedger ledger) {
        return new AccountLedgerResp(ledger.getId(), ledger.getTransactionId(),
                ledger.getTransactionNo(), ledger.getSequenceNo(),
                ledger.getTransactionType().code(), ledger.getAvailableDelta(),
                ledger.getFrozenDelta(), ledger.getTotalDelta(), ledger.getAvailableBalance(),
                ledger.getFrozenBalance(), ledger.getTotalBalance(), ledger.getCurrency(),
                ledger.getBusinessType(), ledger.getBusinessNo(), ledger.getRemark(),
                ledger.getCreatedAt());
    }
}
