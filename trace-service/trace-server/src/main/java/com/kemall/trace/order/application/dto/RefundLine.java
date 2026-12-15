package com.kemall.trace.order.application.dto;

import lombok.Data;

/**
 * 退款请求行（SKU + 数量）。
 */
@Data
public class RefundLine {

    private Long skuId;

    private Long quantity;
}
