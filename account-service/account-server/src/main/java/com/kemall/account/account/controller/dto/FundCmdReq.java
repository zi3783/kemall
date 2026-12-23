package com.kemall.account.account.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 资金命令请求体（充值 / 扣款 / 冻结 / 退款；幂等键走 Idempotency-Key 请求头）。
 *
 * <p>{@code businessNo + businessEventNo} 为业务事件幂等键，必填；
 * 退款场景每笔退款（含部分退款）使用独立 businessEventNo。</p>
 */
public record FundCmdReq(

        @Schema(description = "发生额（最小货币单位，>0）", requiredMode = Schema.RequiredMode.REQUIRED)
        long amount,

        @Schema(description = "币种（须与账户币种一致）", requiredMode = Schema.RequiredMode.REQUIRED)
        String currency,

        @Schema(description = "业务类型（RECHARGE/ORDER/REFUND 等，缺省用命令默认值）")
        String businessType,

        @Schema(description = "业务单号", requiredMode = Schema.RequiredMode.REQUIRED)
        String businessNo,

        @Schema(description = "业务事件号", requiredMode = Schema.RequiredMode.REQUIRED)
        String businessEventNo,

        @Schema(description = "外部业务记录 ID")
        Long businessRefId,

        @Schema(description = "备注（不参与幂等指纹）")
        String remark
) {
}
