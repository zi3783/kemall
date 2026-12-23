package com.kemall.account.account.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 冻结结算请求体（核销 / 解冻，V1 全额：金额取冻结记录金额，不接受传入）。
 */
public record FreezeSettleReq(

        @Schema(description = "冻结时的业务类型", requiredMode = Schema.RequiredMode.REQUIRED)
        String businessType,

        @Schema(description = "冻结时的业务单号", requiredMode = Schema.RequiredMode.REQUIRED)
        String businessNo,

        @Schema(description = "结算业务事件号（缺省 businessNo-CAPTURE / businessNo-RELEASE）")
        String businessEventNo,

        @Schema(description = "备注")
        String remark
) {
}
