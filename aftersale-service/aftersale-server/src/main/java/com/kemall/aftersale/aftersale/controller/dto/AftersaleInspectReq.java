package com.kemall.aftersale.aftersale.controller.dto;

import com.kemall.aftersale.aftersale.application.dto.AftersaleInspectCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 验收登记请求体（店铺端）。
 */
@Data
public class AftersaleInspectReq {

    @Schema(description = "验收轮次（必须为该包裹当前最大轮次 + 1，首验为 1）")
    private Integer inspectionRound;

    @Schema(description = "验收备注")
    private String remark;

    @Schema(description = "验收明细（received = accepted + rejected）")
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "售后商品明细 ID（aftersale_item.id，须属于本包裹寄回明细）")
        private Long aftersaleItemId;

        @Schema(description = "实际收到数量")
        private Long receivedQty;

        @Schema(description = "验收通过数量（触发入库与退款）")
        private Long acceptedQty;

        @Schema(description = "验收不通过数量（不入库、不退款）")
        private Long rejectedQty;

        @Schema(description = "拒收原因编码（rejectedQty > 0 时提供）")
        private String rejectReasonCode;

        @Schema(description = "拒收原因说明（rejectedQty > 0 时提供）")
        private String rejectReason;
    }

    /**
     * 转应用命令。
     */
    public AftersaleInspectCommand toCommand(long tenantId, long shopId, Long operatorId,
                                             String returnNo, String idempotencyKey) {
        List<AftersaleInspectCommand.Item> cmdItems = items == null ? List.of() : items.stream()
                .map(item -> new AftersaleInspectCommand.Item(
                        item.getAftersaleItemId() == null ? 0L : item.getAftersaleItemId(),
                        item.getReceivedQty() == null ? 0L : item.getReceivedQty(),
                        item.getAcceptedQty() == null ? 0L : item.getAcceptedQty(),
                        item.getRejectedQty() == null ? 0L : item.getRejectedQty(),
                        item.getRejectReasonCode(),
                        item.getRejectReason()))
                .toList();
        return new AftersaleInspectCommand(tenantId, shopId, operatorId, returnNo,
                inspectionRound, remark, idempotencyKey, cmdItems);
    }
}
