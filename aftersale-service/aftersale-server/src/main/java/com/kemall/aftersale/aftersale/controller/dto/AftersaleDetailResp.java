package com.kemall.aftersale.aftersale.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 售后单详情响应（聚合包裹 / 验收记录 / 退款关联）。
 */
public record AftersaleDetailResp(

        @Schema(description = "售后单视图（复用订单视图）")
        AftersaleApplyResp aftersale,

        @Schema(description = "退货包裹列表")
        List<ReturnShipmentResp> shipments,

        @Schema(description = "验收记录列表（跨包裹轮次升序）")
        List<InspectionItem> inspections,

        @Schema(description = "退款关联记录列表（创建时间升序）")
        List<RefundItem> refundRecords
) {

    /**
     * 验收记录条目。
     */
    public record InspectionItem(

            @Schema(description = "验收记录 ID")
            Long inspectionId,

            @Schema(description = "退货包裹 ID")
            Long returnShipmentId,

            @Schema(description = "退货包裹单号")
            String returnNo,

            @Schema(description = "验收轮次")
            Integer inspectionRound,

            @Schema(description = "验收结论：10验收中 20全部通过 30部分通过 40全部不通过")
            Integer inspectionStatus,

            @Schema(description = "验收备注")
            String remark,

            @Schema(description = "验收时间")
            LocalDateTime inspectedAt,

            @Schema(description = "验收明细")
            List<InspectionQtyItem> items
    ) {
    }

    /**
     * 验收数量明细。
     */
    public record InspectionQtyItem(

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

    /**
     * 退款关联记录条目。
     */
    public record RefundItem(

            @Schema(description = "退款关联 ID")
            Long id,

            @Schema(description = "Trade 退款单号")
            String refundNo,

            @Schema(description = "Trade 退款单 ID")
            Long tradeRefundOrderId,

            @Schema(description = "本次退款金额（分）")
            Long refundAmount,

            @Schema(description = "状态：0申请中 1审核通过 2退款处理中 3成功 4失败 5关闭")
            Integer status,

            @Schema(description = "失败原因")
            String failureReason,

            @Schema(description = "完成时间")
            LocalDateTime completedAt,

            @Schema(description = "创建时间")
            LocalDateTime createdAt
    ) {
    }
}
