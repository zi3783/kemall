package com.kemall.aftersale.aftersale.controller.dto;

import com.kemall.aftersale.aftersale.application.dto.AftersaleAuditCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 售后审核请求体（店铺端）。
 */
@Data
public class AftersaleAuditReq {

    @Schema(description = "审核轮次（必须为当前最大轮次 + 1）")
    private Integer auditRound;

    @Schema(description = "审核结论：1通过 2拒绝")
    private Integer result;

    @Schema(description = "拒绝原因（拒绝时必填）")
    private String rejectReason;

    @Schema(description = "审核备注")
    private String auditRemark;

    @Schema(description = "通过明细（通过时必填，按售后明细 ID 指定通过数量/金额）")
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "售后商品明细 ID（aftersale_item.id）")
        private Long aftersaleItemId;

        @Schema(description = "通过数量（> 0，累计不超过申请数量）")
        private Long approvedQty;

        @Schema(description = "通过金额（分，可空按申请口径同比例分摊）")
        private Long approvedAmount;
    }

    /**
     * 转应用命令。
     */
    public AftersaleAuditCommand toCommand(long tenantId, long shopId, Long operatorId,
                                           String aftersaleNo, String idempotencyKey) {
        List<AftersaleAuditCommand.Item> cmdItems = items == null ? List.of() : items.stream()
                .map(item -> new AftersaleAuditCommand.Item(
                        item.getAftersaleItemId() == null ? 0L : item.getAftersaleItemId(),
                        item.getApprovedQty() == null ? 0L : item.getApprovedQty(),
                        item.getApprovedAmount()))
                .toList();
        return new AftersaleAuditCommand(tenantId, shopId, operatorId, aftersaleNo, auditRound,
                result, rejectReason, auditRemark, idempotencyKey, cmdItems);
    }
}
