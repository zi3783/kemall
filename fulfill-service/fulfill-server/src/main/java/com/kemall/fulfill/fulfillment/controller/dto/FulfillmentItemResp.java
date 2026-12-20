package com.kemall.fulfill.fulfillment.controller.dto;

import com.kemall.fulfill.fulfillment.domain.model.FulfillmentOrderItem;
import lombok.Builder;
import lombok.Data;

/**
 * 履约商品明细响应。
 */
@Data
@Builder
public class FulfillmentItemResp {

    private Long fulfillmentItemId;

    private Long orderItemId;

    private Long skuId;

    private String spuName;

    private String skuName;

    private String skuSpecJson;

    private Long requiredQuantity;

    private Long shippedQuantity;

    private Long receivedQuantity;

    private Long cancelledQuantity;

    private Long pendingQuantity;

    public static FulfillmentItemResp from(FulfillmentOrderItem item) {
        return FulfillmentItemResp.builder()
                .fulfillmentItemId(item.getId())
                .orderItemId(item.getOrderItemId())
                .skuId(item.getSkuId())
                .spuName(item.getSpuName())
                .skuName(item.getSkuName())
                .skuSpecJson(item.getSkuSpecJson())
                .requiredQuantity(item.getRequiredQuantity())
                .shippedQuantity(item.getShippedQuantity())
                .receivedQuantity(item.getReceivedQuantity())
                .cancelledQuantity(item.getCancelledQuantity())
                .pendingQuantity(item.pendingQuantity())
                .build();
    }
}
