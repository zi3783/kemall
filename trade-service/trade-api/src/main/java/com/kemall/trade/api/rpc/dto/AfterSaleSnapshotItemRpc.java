package com.kemall.trade.api.rpc.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 订单售后快照明细：含价格快照与售后占用计数。
 */
@Data
public class AfterSaleSnapshotItemRpc implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 订单商品明细 ID（trade_order_item.id） */
    private Long orderItemId;

    private Long skuId;

    private String productName;

    private String skuName;

    private String skuSpecJson;

    private String mainImage;

    /** 购买数量 */
    private Long quantity;

    /** 成交单价（分） */
    private Long unitPrice;

    /** 原商品金额（分） */
    private Long originalAmount;

    /** 优惠分摊金额（分） */
    private Long discountAmount;

    /** 实付金额（分） */
    private Long payableAmount;

    /** 已退款数量 */
    private Long refundedQuantity;

    /** 退款处理中数量 */
    private Long refundingQuantity;

    /** 售后占用数量（active 售后单已预留，未进退款） */
    private Long afterSaleLockedQuantity;

    /** 可售后余量 = quantity - refunded - refunding - afterSaleLocked */
    private Long afterSaleAvailableQuantity;
}
