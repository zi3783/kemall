package com.kemall.account.account.controller.dto;

import com.kemall.account.account.domain.model.AccountTransaction;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * 资金流水视图（account_transaction）。
 */
public record AccountTransactionResp(

        @Schema(description = "交易 ID")
        Long transactionId,

        @Schema(description = "交易号（TX + 雪花 ID）")
        String transactionNo,

        @Schema(description = "账户 ID")
        long accountId,

        @Schema(description = "交易类型：1入金 2出金 3冻结 4核销 5解冻 6退款 7调整")
        int transactionType,

        @Schema(description = "发生额（最小货币单位，恒为正）")
        long amount,

        @Schema(description = "币种")
        String currency,

        @Schema(description = "业务类型（PAYMENT/REFUND/RECHARGE/ADJUSTMENT 等）")
        String businessType,

        @Schema(description = "业务单号")
        String businessNo,

        @Schema(description = "业务事件号")
        String businessEventNo,

        @Schema(description = "外部业务记录 ID")
        Long businessRefId,

        @Schema(description = "关联交易 ID（冻结与核销/解冻互指）")
        Long relatedTransactionId,

        @Schema(description = "状态：1成功 2失败")
        int status,

        @Schema(description = "备注")
        String remark,

        @Schema(description = "发生时间")
        LocalDateTime occurredAt,

        @Schema(description = "创建时间")
        LocalDateTime createdAt
) {

    public static AccountTransactionResp from(AccountTransaction transaction) {
        return new AccountTransactionResp(transaction.getId(), transaction.getTransactionNo(),
                transaction.getAccountId(), transaction.getTransactionType().code(),
                transaction.getAmount(), transaction.getCurrency(), transaction.getBusinessType(),
                transaction.getBusinessNo(), transaction.getBusinessEventNo(),
                transaction.getBusinessRefId(), transaction.getRelatedTransactionId(),
                transaction.getStatus().code(), transaction.getRemark(),
                transaction.getOccurredAt(), transaction.getCreatedAt());
    }
}
