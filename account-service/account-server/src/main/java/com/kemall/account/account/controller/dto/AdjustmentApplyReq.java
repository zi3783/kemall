package com.kemall.account.account.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 调账申请请求体。
 */
public record AdjustmentApplyReq(

        @Schema(description = "调整方向：1 调增 2 调减", requiredMode = Schema.RequiredMode.REQUIRED)
        int adjustmentType,

        @Schema(description = "调整金额（最小货币单位，>0）", requiredMode = Schema.RequiredMode.REQUIRED)
        long amount,

        @Schema(description = "原因码（如 CS_COMPENSATION）", requiredMode = Schema.RequiredMode.REQUIRED)
        String reasonCode,

        @Schema(description = "原因描述", requiredMode = Schema.RequiredMode.REQUIRED)
        String reasonDesc
) {
}
