package com.kemall.account.account.application.dto;

import com.kemall.account.account.domain.model.AccountAdjustment;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * 调整单视图（申请 / 审批 / 执行结果共用）。
 */
public record AdjustmentResp(

        @Schema(description = "调整单 ID")
        Long adjustmentId,

        @Schema(description = "调整单号（ADJ + 雪花 ID）")
        String adjustmentNo,

        @Schema(description = "账户 ID")
        long accountId,

        @Schema(description = "调整方向：1 调增 2 调减")
        int adjustmentType,

        @Schema(description = "调整金额（最小货币单位）")
        long amount,

        @Schema(description = "原因码")
        String reasonCode,

        @Schema(description = "原因描述")
        String reasonDesc,

        @Schema(description = "状态：0待审批 1已通过 2已拒绝 3已执行 4已取消")
        int status,

        @Schema(description = "申请人")
        long applicantId,

        @Schema(description = "审批人（未审批为空）")
        Long approverId,

        @Schema(description = "审批备注")
        String approvalRemark,

        @Schema(description = "执行产生的交易 ID（未执行为空）")
        Long transactionId,

        @Schema(description = "申请时间")
        LocalDateTime appliedAt,

        @Schema(description = "审批时间")
        LocalDateTime approvedAt,

        @Schema(description = "执行时间")
        LocalDateTime executedAt
) {

    public static AdjustmentResp from(AccountAdjustment adjustment) {
        return new AdjustmentResp(adjustment.getId(), adjustment.getAdjustmentNo(),
                adjustment.getAccountId(), adjustment.getAdjustmentType().code(),
                adjustment.getAmount(), adjustment.getReasonCode(), adjustment.getReasonDesc(),
                adjustment.getStatus().code(), adjustment.getApplicantId(), adjustment.getApproverId(),
                adjustment.getApprovalRemark(), adjustment.getTransactionId(),
                adjustment.getAppliedAt(), adjustment.getApprovedAt(), adjustment.getExecutedAt());
    }
}
