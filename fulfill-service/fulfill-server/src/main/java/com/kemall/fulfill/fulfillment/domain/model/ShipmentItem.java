package com.kemall.fulfill.fulfillment.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 发货商品明细（shipment_item）：本次包裹实际发出的商品与数量。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShipmentItem {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long fulfillmentOrderId;

    private Long shipmentId;

    private Long fulfillmentOrderItemId;

    private Long orderId;

    private Long orderItemId;

    private Long skuId;

    private String skuName;

    private String skuSpecJson;

    /** 本次包裹发货数量 */
    private Long quantity;

    public static ShipmentItem create(Long id, Long tenantId, Long shopId, Long fulfillmentOrderId,
                                      Long shipmentId, Long fulfillmentOrderItemId, Long orderId,
                                      Long orderItemId, Long skuId, String skuName, String skuSpecJson,
                                      Long quantity) {
        return ShipmentItem.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .fulfillmentOrderId(fulfillmentOrderId)
                .shipmentId(shipmentId)
                .fulfillmentOrderItemId(fulfillmentOrderItemId)
                .orderId(orderId)
                .orderItemId(orderItemId)
                .skuId(skuId)
                .skuName(skuName)
                .skuSpecJson(skuSpecJson)
                .quantity(quantity)
                .build();
    }
}
