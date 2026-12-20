package com.kemall.fulfill.fulfillment.controller.dto;

import com.kemall.fulfill.fulfillment.application.dto.ShipmentCreateCommand;
import lombok.Data;

import java.util.List;

/**
 * 创建发货单请求（店铺端）。
 *
 * <p>{@code carrierCode} 与 {@code trackingNo} 要么同时为空（建 20 待发货包裹），
 * 要么同时提供（建 30 已发货包裹并推进履约进度）。</p>
 */
@Data
public class ShipmentCreateRequest {

    private String carrierCode;

    private String carrierName;

    private String trackingNo;

    private String senderName;

    private String senderPhone;

    private String senderAddress;

    private String remark;

    /** 本包裹发出的商品行（orderItemId 必须在本次履约单内且不重复） */
    private List<Item> items;

    @Data
    public static class Item {

        private Long orderItemId;

        private Long quantity;
    }

    public ShipmentCreateCommand toCommand(long tenantId, long shopId, String fulfillmentNo,
                                           String idempotencyKey) {
        List<ShipmentCreateCommand.Item> lines = items == null ? List.of()
                : items.stream()
                        .map(item -> new ShipmentCreateCommand.Item(
                                item.getOrderItemId() == null ? 0L : item.getOrderItemId(),
                                item.getQuantity() == null ? 0L : item.getQuantity()))
                        .toList();
        return new ShipmentCreateCommand(tenantId, shopId, fulfillmentNo, carrierCode, carrierName,
                trackingNo, senderName, senderPhone, senderAddress, remark, idempotencyKey, lines);
    }
}
