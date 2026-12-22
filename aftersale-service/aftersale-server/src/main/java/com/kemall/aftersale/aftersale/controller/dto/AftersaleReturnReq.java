package com.kemall.aftersale.aftersale.controller.dto;

import com.kemall.aftersale.aftersale.application.dto.AftersaleReturnCommand;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 创建退货包裹请求体（消费者端）。
 */
@Data
public class AftersaleReturnReq {

    @Schema(description = "寄件人姓名")
    private String senderName;

    @Schema(description = "寄件人电话")
    private String senderPhone;

    @Schema(description = "承运商编码（与运单号同时提供则建单即寄出）")
    private String carrierCode;

    @Schema(description = "承运商名称")
    private String carrierName;

    @Schema(description = "运单号")
    private String trackingNo;

    @Schema(description = "寄回明细（按售后明细 ID 指定数量）")
    private List<Item> items;

    @Data
    public static class Item {

        @Schema(description = "售后商品明细 ID（aftersale_item.id）")
        private Long aftersaleItemId;

        @Schema(description = "本包裹寄回数量")
        private Long returnQty;
    }

    /**
     * 转应用命令（shopId 由售后单定位后回填）。
     */
    public AftersaleReturnCommand toCommand(long tenantId, long userId,
                                            String aftersaleNo, String idempotencyKey) {
        List<AftersaleReturnCommand.Item> cmdItems = items == null ? List.of() : items.stream()
                .map(item -> new AftersaleReturnCommand.Item(
                        item.getAftersaleItemId() == null ? 0L : item.getAftersaleItemId(),
                        item.getReturnQty() == null ? 0L : item.getReturnQty()))
                .toList();
        return new AftersaleReturnCommand(tenantId, userId, 0L, aftersaleNo,
                senderName, senderPhone, carrierCode, carrierName, trackingNo,
                idempotencyKey, cmdItems);
    }
}
