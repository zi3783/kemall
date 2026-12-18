package com.kemall.trade.order.controller.dto;

import lombok.Data;

/**
 * 下单请求。
 */
@Data
public class CreateOrderRequest {

    private Long shopId;

    private String currency;
}
