package com.kemall.fulfill.fulfillment.controller.dto;

import com.kemall.fulfill.fulfillment.application.dto.ShipmentDispatchCommand;
import lombok.Data;

/**
 * 确认发货请求：必须同时提供物流公司编码与运单号。
 */
@Data
public class ShipmentDispatchRequest {

    private String carrierCode;

    private String carrierName;

    private String trackingNo;

    public ShipmentDispatchCommand toCommand(long tenantId, long shopId, String fulfillmentNo,
                                             String shipmentNo, String idempotencyKey) {
        return new ShipmentDispatchCommand(tenantId, shopId, fulfillmentNo, shipmentNo,
                carrierCode, carrierName, trackingNo, idempotencyKey);
    }
}
