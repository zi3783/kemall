package com.kemall.account.account.controller.dto;

import com.kemall.account.account.domain.model.AccountOperation;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * 资金操作结果视图（按幂等键查询）。
 */
public record AccountOperationResp(

        @Schema(description = "操作 ID")
        Long operationId,

        @Schema(description = "账户 ID")
        long accountId,

        @Schema(description = "命令类型：1入金 2出金 3冻结 4核销 5解冻 6退款 7调整")
        int operationType,

        @Schema(description = "幂等键")
        String idempotencyKey,

        @Schema(description = "状态：0处理中 1成功 2失败")
        int status,

        @Schema(description = "关联交易 ID（成功时存在）")
        Long transactionId,

        @Schema(description = "结果码")
        String resultCode,

        @Schema(description = "结果描述")
        String resultMessage,

        @Schema(description = "首次成功结果快照（JSON，命令响应结构）")
        String resultPayload,

        @Schema(description = "创建时间")
        LocalDateTime createdAt,

        @Schema(description = "结论时间（处理中为空）")
        LocalDateTime completedAt
) {

    public static AccountOperationResp from(AccountOperation operation) {
        return new AccountOperationResp(operation.getId(), operation.getAccountId(),
                operation.getOperationType().code(), operation.getIdempotencyKey(),
                operation.getStatus().code(), operation.getTransactionId(),
                operation.getResultCode(), operation.getResultMessage(),
                operation.getResultPayload(), operation.getCreatedAt(), operation.getCompletedAt());
    }
}
