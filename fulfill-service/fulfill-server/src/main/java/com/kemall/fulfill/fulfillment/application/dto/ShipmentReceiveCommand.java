package com.kemall.fulfill.fulfillment.application.dto;

/**
 * 店铺手工确认签收命令（一个包裹一次签收）。
 */
public record ShipmentReceiveCommand(long tenantId,
                                     long shopId,
                                     String fulfillmentNo,
                                     String shipmentNo,
                                     Long signedBy,
                                     String idempotencyKey) {
}
