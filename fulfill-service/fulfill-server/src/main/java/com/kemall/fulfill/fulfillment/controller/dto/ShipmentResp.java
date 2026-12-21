package com.kemall.fulfill.fulfillment.controller.dto;

import com.kemall.fulfill.fulfillment.domain.model.Shipment;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 包裹响应（履约单详情内展示）。
 */
@Data
@Builder
public class ShipmentResp {

    private String shipmentNo;

    /** 20待发货 30已发货 40运输中 50派送中 60已签收 70异常 80已取消 */
    private Integer status;

    private String carrierCode;

    private String carrierName;

    private String trackingNo;

    private LocalDateTime shippedAt;

    private LocalDateTime signedAt;

    /** 签收来源：1物流回调 2店铺 3消费者 4系统 */
    private Integer signedSource;

    private Long totalQuantity;

    private List<ShipmentItemResp> items;

    public static ShipmentResp from(Shipment shipment) {
        return ShipmentResp.builder()
                .shipmentNo(shipment.getShipmentNo())
                .status(shipment.getStatus() == null ? null : shipment.getStatus().code())
                .carrierCode(shipment.getCarrierCode())
                .carrierName(shipment.getCarrierName())
                .trackingNo(shipment.getTrackingNo())
                .shippedAt(shipment.getShippedAt())
                .signedAt(shipment.getSignedAt())
                .signedSource(shipment.getSignedSource())
                .totalQuantity(shipment.totalQuantity())
                .items(shipment.getItems() == null ? List.of()
                        : shipment.getItems().stream().map(ShipmentItemResp::from).toList())
                .build();
    }
}
