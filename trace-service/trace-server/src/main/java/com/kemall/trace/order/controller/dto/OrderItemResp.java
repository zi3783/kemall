package com.kemall.trace.order.controller.dto;

import com.kemall.trace.order.domain.model.TradeOrderItem;
import lombok.Builder;
import lombok.Data;

/**
 * 订单商品明细响应。
 */
@Data
@Builder
public class OrderItemResp {

    private Long skuId;

    private Long spuId;

    private String productName;

    private String skuName;

    private String skuSpecJson;

    private String mainImage;

    private Long quantity;

    private Long refundedQuantity;

    private Long unitPrice;

    private Long payableAmount;

    private Long refundedAmount;

    public static OrderItemResp from(TradeOrderItem item) {
        return OrderItemResp.builder()
                .skuId(item.getSkuId())
                .spuId(item.getSpuId())
                .productName(item.getProductName())
                .skuName(item.getSkuName())
                .skuSpecJson(item.getSkuSpecJson())
                .mainImage(item.getMainImage())
                .quantity(item.getQuantity())
                .refundedQuantity(item.getRefundedQuantity())
                .unitPrice(item.getUnitPrice())
                .payableAmount(item.getPayableAmount())
                .refundedAmount(item.getRefundedAmount())
                .build();
    }
}
