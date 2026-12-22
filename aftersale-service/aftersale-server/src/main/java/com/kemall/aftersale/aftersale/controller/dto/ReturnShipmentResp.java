package com.kemall.aftersale.aftersale.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 退货包裹响应。
 */
public record ReturnShipmentResp(

        @Schema(description = "退货包裹 ID")
        Long returnShipmentId,

        @Schema(description = "退货包裹单号")
        String returnNo,

        @Schema(description = "承运商编码")
        String carrierCode,

        @Schema(description = "承运商名称")
        String carrierName,

        @Schema(description = "运单号")
        String trackingNo,

        @Schema(description = "包裹状态：10待寄出 20运输中 30已签收 40物流异常 50已取消")
        Integer status,

        @Schema(description = "寄出时间")
        LocalDateTime shippedAt,

        @Schema(description = "签收时间")
        LocalDateTime receivedAt,

        @Schema(description = "寄回明细")
        List<Item> items
) {

    public record Item(

            @Schema(description = "售后商品明细 ID")
            Long aftersaleItemId,

            @Schema(description = "本包裹寄回数量")
            Long returnQty
    ) {
    }
}
