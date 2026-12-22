package com.kemall.aftersale.shipment.domain.model;

import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 退货包裹聚合根（aftersale_return_shipment + aftersale_return_shipment_item）。
 *
 * <p>一张售后单可多个包裹分批寄回；物流签收（30）不等于验收通过，
 * 验收以 aftersale_inspection 为准。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReturnShipment {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long aftersaleId;

    /** 退货包裹业务单号 */
    private String returnNo;

    private String carrierCode;

    private String carrierName;

    private String trackingNo;

    private String senderName;

    private String senderPhone;

    private String receiverName;

    private String receiverPhone;

    /** 退货地址快照 */
    private String receiverAddress;

    private ReturnShipmentStatus status;

    private LocalDateTime shippedAt;

    private LocalDateTime receivedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @Builder.Default
    private List<ReturnShipmentItem> items = new ArrayList<>();

    /**
     * 创建退货包裹（10 待寄出）。
     */
    public static ReturnShipment create(Long id, Long tenantId, Long shopId, Long aftersaleId,
                                        String returnNo, String senderName, String senderPhone,
                                        List<ReturnShipmentItem> items) {
        if (items == null || items.isEmpty()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_QTY_REQUIRED);
        }
        ReturnShipment shipment = ReturnShipment.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId)
                .aftersaleId(aftersaleId)
                .returnNo(returnNo)
                .status(ReturnShipmentStatus.WAIT_SHIP)
                .senderName(senderName)
                .senderPhone(senderPhone)
                .items(new ArrayList<>(items))
                .build();
        shipment.items.forEach(item -> {
            if (item.getReturnQty() == null || item.getReturnQty() <= 0) {
                throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_QTY_REQUIRED);
            }
            item.setReturnShipmentId(id);
        });
        return shipment;
    }

    /**
     * 填写物流信息（10 待寄出 → 20 运输中）；编码与运单号必须同时提供。
     */
    public void dispatch(String carrierCode, String carrierName, String trackingNo, LocalDateTime now) {
        if (carrierCode == null || carrierCode.isBlank() || trackingNo == null || trackingNo.isBlank()) {
            throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_CARRIER_FIELDS_INVALID);
        }
        if (this.status != ReturnShipmentStatus.WAIT_SHIP) {
            throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_STATUS_INVALID,
                    java.util.Map.of("status", String.valueOf(this.status.code())));
        }
        this.carrierCode = carrierCode;
        this.carrierName = carrierName;
        this.trackingNo = trackingNo;
        this.status = ReturnShipmentStatus.SHIPPING;
        this.shippedAt = now;
    }

    /**
     * 物流签收（20 → 30）。签收 ≠ 验收，售后单仅推进至 60 待验收。
     */
    public void markSigned(LocalDateTime now) {
        if (this.status != ReturnShipmentStatus.SHIPPING) {
            throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_STATUS_INVALID,
                    java.util.Map.of("status", String.valueOf(this.status.code())));
        }
        this.status = ReturnShipmentStatus.SIGNED;
        this.receivedAt = now;
    }

    /**
     * 物流异常（20 → 40）。
     */
    public void markAbnormal() {
        if (this.status != ReturnShipmentStatus.SHIPPING) {
            throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_STATUS_INVALID,
                    java.util.Map.of("status", String.valueOf(this.status.code())));
        }
        this.status = ReturnShipmentStatus.ABNORMAL;
    }

    /**
     * 取消（10/20 → 50，售后单取消联动；已占用退货数量释放）。
     */
    public void cancel() {
        if (this.status == ReturnShipmentStatus.SIGNED || this.status == ReturnShipmentStatus.CANCELLED) {
            throw new AftersaleBusinessException(AftersaleErrorCode.SHIPMENT_STATUS_INVALID,
                    java.util.Map.of("status", String.valueOf(this.status.code())));
        }
        this.status = ReturnShipmentStatus.CANCELLED;
    }
}
