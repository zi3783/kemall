package com.kemall.trace.order.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 退款请求（SKU 维度）。
 */
@Data
@Schema(description = "退款请求")
public class RefundRequest {

    @Schema(description = "退款明细（同一次退款内 SKU 不允许重复）")
    private List<RefundLine> lines;

    @Schema(description = "退款原因")
    private String reason;

    /**
     * 退款行。
     */
    @Data
    @Schema(description = "退款行")
    public static class RefundLine {

        @Schema(description = "SKU ID")
        private Long skuId;

        @Schema(description = "退款数量（不得超过购买数量 - 已退数量）")
        private Long quantity;
    }
}
