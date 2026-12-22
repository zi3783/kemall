package com.kemall.aftersale.aftersale.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 售后申请响应。
 */
public record AftersaleApplyResp(

        @Schema(description = "售后单号")
        String aftersaleNo,

        @Schema(description = "Trade 订单号")
        String orderNo,

        @Schema(description = "售后类型：1仅退款 2退货退款")
        Integer type,

        @Schema(description = "售后状态：10申请中 20审核通过 30审核拒绝 40等待退货 50退货运输中 60待验收 70验收不通过 80处理中 90退款中 110完成 120取消")
        Integer status,

        @Schema(description = "币种")
        String currency,

        @Schema(description = "申请退款金额（分）")
        Long applyAmount,

        @Schema(description = "申请时间")
        LocalDateTime appliedAt,

        @Schema(description = "申请明细")
        List<Item> items
) {

    public record Item(

            @Schema(description = "Trade 订单商品明细 ID")
            Long orderItemId,

            @Schema(description = "SKU ID")
            Long skuId,

            @Schema(description = "商品名称快照")
            String productName,

            @Schema(description = "SKU 名称快照")
            String skuName,

            @Schema(description = "SKU 图片快照")
            String skuImage,

            @Schema(description = "申请售后数量")
            Long applyQty,

            @Schema(description = "申请退款金额（分）")
            Long applyAmount
    ) {
    }
}
