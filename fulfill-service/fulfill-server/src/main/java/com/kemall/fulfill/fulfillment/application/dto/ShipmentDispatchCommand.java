package com.kemall.fulfill.fulfillment.application.dto;

/**
 * 确认发货命令（店铺端把 20 待发货包裹交给物流）。
 */
public record ShipmentDispatchCommand(long tenantId,
                                      long shopId,
                                      String fulfillmentNo,
                                      String shipmentNo,
                                      String carrierCode,
                                      String carrierName,
                                      String trackingNo,
                                      String idempotencyKey) {
}
