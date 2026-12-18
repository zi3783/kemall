package com.kemall.trade.order.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * C 端发起支付请求。
 */
@Data
@Schema(description = "发起支付请求")
public class PayRequest {

    @Schema(description = "用户选择的支付方式，本期作为支付通道类型透传（空则默认 STUB）")
    private String paymentMethod;
}
