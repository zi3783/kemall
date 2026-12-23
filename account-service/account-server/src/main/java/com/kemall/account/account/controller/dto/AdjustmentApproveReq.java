package com.kemall.account.account.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 调账审批请求体。
 */
public record AdjustmentApproveReq(

        @Schema(description = "审批结论：true 通过 / false 拒绝", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean approved,

        @Schema(description = "审批备注")
        String approvalRemark
) {
}
