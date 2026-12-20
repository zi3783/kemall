package com.kemall.fulfill.fulfillment.controller.dto;

import com.kemall.fulfill.fulfillment.domain.model.Shipment;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 创建发货单响应。
 */
@Data
@Builder
public class ShipmentCreateResp {

    private String fulfillmentNo;

    private String shipmentNo;

    /** 20待发货（未提供运单号） / 30已发货（提供运单号） */
    private Integer status;

    private String carrierCode;

    private String carrierName;

    private String trackingNo;

    private LocalDateTime shippedAt;

    private Long totalQuantity;

    public static ShipmentCreateResp from(Shipment shipment, String fulfillmentNo) {
        return ShipmentCreateResp.builder()
                .fulfillmentNo(fulfillmentNo)
                .shipmentNo(shipment.getShipmentNo())
                .status(shipment.getStatus() == null ? null : shipment.getStatus().code())
                .carrierCode(shipment.getCarrierCode())
                .carrierName(shipment.getCarrierName())
                .trackingNo(shipment.getTrackingNo())
                .shippedAt(shipment.getShippedAt())
                .totalQuantity(shipment.totalQuantity())
                .build();
    }
}
