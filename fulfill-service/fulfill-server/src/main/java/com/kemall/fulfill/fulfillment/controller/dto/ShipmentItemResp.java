package com.kemall.fulfill.fulfillment.controller.dto;

import com.kemall.fulfill.fulfillment.domain.model.ShipmentItem;
import lombok.Builder;
import lombok.Data;

/**
 * 发货商品明细响应。
 */
@Data
@Builder
public class ShipmentItemResp {

    private Long orderItemId;

    private Long skuId;

    private String skuName;

    private String skuSpecJson;

    private Long quantity;

    public static ShipmentItemResp from(ShipmentItem item) {
        return ShipmentItemResp.builder()
                .orderItemId(item.getOrderItemId())
                .skuId(item.getSkuId())
                .skuName(item.getSkuName())
                .skuSpecJson(item.getSkuSpecJson())
                .quantity(item.getQuantity())
                .build();
    }
}
