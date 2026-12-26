package com.kemall.marketing.calculation.application.command;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 营销试算命令（订单组 → 子订单 → 明细行）。
 */
@Data
public class CalculationCommand {

    @NotBlank(message = "订单组号不能为空")
    @Size(max = 64, message = "订单组号长度不能超过64")
    private String orderGroupNo;

    @NotEmpty(message = "子订单不能为空")
    @Size(max = 20, message = "子订单数量不能超过20")
    @Valid
    private List<SubOrderCommand> subOrders;

    /** 可选：本次试算使用的用户优惠券编码（本阶段最多 1 张） */
    @Size(max = 64, message = "优惠券编码长度不能超过64")
    private String couponCode;

    @Data
    public static class SubOrderCommand {

        @NotBlank(message = "子订单号不能为空")
        @Size(max = 64, message = "子订单号长度不能超过64")
        private String orderNo;

        @NotNull(message = "店铺ID不能为空")
        @PositiveOrZero(message = "店铺ID不能为负数")
        private Long shopId;

        @NotEmpty(message = "明细行不能为空")
        @Size(max = 200, message = "单个子订单明细行不能超过200")
        @Valid
        private List<ItemCommand> items;
    }

    @Data
    public static class ItemCommand {

        @NotNull(message = "明细行号不能为空")
        @PositiveOrZero(message = "明细行号不能为负数")
        private Long lineNo;

        @NotNull(message = "商品SKU不能为空")
        @Positive(message = "商品SKU必须大于0")
        private Long skuId;

        @PositiveOrZero(message = "分类ID不能为负数")
        private long categoryId;

        @PositiveOrZero(message = "品牌ID不能为负数")
        private long brandId;

        @Positive(message = "购买数量必须大于0")
        private int quantity;

        @PositiveOrZero(message = "单价不能为负数")
        private long unitPrice;

        /** 行金额（分），由交易侧计算后传入 */
        @PositiveOrZero(message = "行金额不能为负数")
        private long lineAmount;
    }
}
