package com.kemall.aftersale.aftersale.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 验收登记响应。
 */
public record AftersaleInspectionResp(

        @Schema(description = "验收记录 ID")
        Long inspectionId,

        @Schema(description = "售后单号")
        String aftersaleNo,

        @Schema(description = "退货包裹单号")
        String returnNo,

        @Schema(description = "验收轮次")
        Integer inspectionRound,

        @Schema(description = "验收结论：10验收中 20全部通过 30部分通过 40全部不通过")
        Integer inspectionStatus,

        @Schema(description = "售后单状态（验收联动后）：60待验收 70验收不通过 80处理中")
        Integer aftersaleStatus,

        @Schema(description = "验收备注")
        String remark,

        @Schema(description = "验收时间")
        LocalDateTime inspectedAt,

        @Schema(description = "验收明细")
        List<Item> items
) {

    public record Item(

            @Schema(description = "售后商品明细 ID")
            Long aftersaleItemId,

            @Schema(description = "实际收到数量")
            Long receivedQty,

            @Schema(description = "验收通过数量")
            Long acceptedQty,

            @Schema(description = "验收不通过数量")
            Long rejectedQty,

            @Schema(description = "拒收原因编码")
            String rejectReasonCode,

            @Schema(description = "拒收原因说明")
            String rejectReason
    ) {
    }
}
