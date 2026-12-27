package com.kemall.trade.order.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 结算试算请求。
 */
@Data
public class SettlementRequest {

    @Schema(description = "指定店铺；为空表示按购物车全量分组")
    private Long shopId;

    @Schema(description = "币种（ISO 4217）；为空由购物车分组推导")
    private String currency;

    @Schema(description = "选用的用户优惠券编码（可选，本阶段最多 1 张）")
    private String couponCode;
}
