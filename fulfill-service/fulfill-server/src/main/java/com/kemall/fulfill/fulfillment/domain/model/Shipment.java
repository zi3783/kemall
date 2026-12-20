package com.kemall.fulfill.fulfillment.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 发货单/包裹聚合（shipment）。
 *
 * <p>V1：一个包裹对应一个承运商 + 一个运单号；收货地址在创建时从履约单快照复制，
 * 之后只读本包裹快照。创建时携带运单号即 30 已发货，否则 20 待发货。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Shipment {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long fulfillmentOrderId;

    /** 发货单号（SH + 雪花ID） */
    private String shipmentNo;

    private ShipmentStatus status;

    private String carrierCode;

    private String carrierName;

    private String trackingNo;

    private String senderName;

    private String senderPhone;

    private String senderAddress;

    private String receiverName;

    private String receiverPhone;

    private String receiverCountry;

    private String receiverState;

    private String receiverCity;

    private String receiverDistrict;

    private String receiverAddress;

    private String receiverPostalCode;

    private LocalDateTime shippedAt;

    private LocalDateTime signedAt;

    private Integer signedSource;

    private Long signedBy;

    private LocalDateTime canceledAt;

    private String remark;

    private Integer version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /** 本次包裹发货明细（按 fulfillmentOrderItemId 升序） */
    private List<ShipmentItem> items;

    /**
     * 新建包裹：收货地址从履约单快照复制；运单号为空表示待发货。
     */
    public static Shipment create(Long id, Long tenantId, Long shopId, Long fulfillmentOrderId,
                                  String shipmentNo, ShipmentStatus status, String carrierCode,
                                  String carrierName, String trackingNo, String senderName,
                                  String senderPhone, String senderAddress, FulfillmentReceiver receiver,
                                  LocalDateTime shippedAt, String remark, List<ShipmentItem> items) {
        return Shipment.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .fulfillmentOrderId(fulfillmentOrderId)
                .shipmentNo(shipmentNo)
                .status(status)
                .carrierCode(carrierCode)
                .carrierName(carrierName)
                .trackingNo(trackingNo)
                .senderName(senderName)
                .senderPhone(senderPhone)
                .senderAddress(senderAddress)
                .receiverName(receiver.receiverName())
                .receiverPhone(receiver.receiverPhone())
                .receiverCountry(receiver.country())
                .receiverState(receiver.state())
                .receiverCity(receiver.city())
                .receiverDistrict(receiver.district())
                .receiverAddress(receiver.address())
                .receiverPostalCode(receiver.postalCode())
                .shippedAt(shippedAt)
                .remark(remark)
                .version(0)
                .items(items)
                .build();
    }

    /**
     * 本包裹商品总件数。
     */
    public long totalQuantity() {
        return items == null ? 0L : items.stream()
                .mapToLong(item -> item.getQuantity() == null ? 0L : item.getQuantity()).sum();
    }
}
