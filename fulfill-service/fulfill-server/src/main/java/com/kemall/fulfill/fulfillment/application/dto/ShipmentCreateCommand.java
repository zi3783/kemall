package com.kemall.fulfill.fulfillment.application.dto;

import java.util.List;

/**
 * 创建发货单命令（店铺端选商品 / 指定数量 / 可拆包）。
 */
public record ShipmentCreateCommand(long tenantId,
                                    long shopId,
                                    String fulfillmentNo,
                                    String carrierCode,
                                    String carrierName,
                                    String trackingNo,
                                    String senderName,
                                    String senderPhone,
                                    String senderAddress,
                                    String remark,
                                    String idempotencyKey,
                                    List<Item> items) {

    /**
     * 本包裹要发出的履约明细行（按交易订单商品明细 ID 指定数量）。
     */
    public record Item(long orderItemId, long quantity) {
    }
}
