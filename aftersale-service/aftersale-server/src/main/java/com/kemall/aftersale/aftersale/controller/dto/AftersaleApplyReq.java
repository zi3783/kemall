package com.kemall.aftersale.aftersale.controller.dto;

import com.kemall.aftersale.aftersale.application.dto.AftersaleApplyCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 售后申请请求体（消费者端）。
 */
@Data
public class AftersaleApplyReq {

    @Schema(description = "店铺 ID（订单所属店铺）")
    @NotNull
    private Long shopId;

    @Schema(description = "售后类型：1仅退款 2退货退款")
    @NotNull
    private Integer type;

    @Schema(description = "售后原因编码")
    @NotBlank
    private String reasonCode;

    @Schema(description = "售后原因描述")
    private String reasonDesc;

    @Schema(description = "申请明细（按订单商品明细 ID 指定数量）")
    @NotEmpty
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "Trade 订单商品明细 ID")
        @NotNull
        private Long orderItemId;

        @Schema(description = "申请售后数量")
        @NotNull
        private Long quantity;
    }

    /**
     * 转应用命令（商品信息以 Trade 快照为准，请求不携带 SKU）。
     */
    public AftersaleApplyCommand toCommand(long tenantId, long userId, String orderNo,
                                           String idempotencyKey) {
        List<AftersaleApplyCommand.Item> cmdItems = items == null ? List.of() : items.stream()
                .map(item -> new AftersaleApplyCommand.Item(
                        item.getOrderItemId() == null ? 0L : item.getOrderItemId(),
                        item.getQuantity() == null ? 0L : item.getQuantity()))
                .toList();
        return new AftersaleApplyCommand(tenantId, userId, shopId == null ? 0L : shopId,
                orderNo, type, reasonCode, reasonDesc, idempotencyKey, cmdItems);
    }
}
