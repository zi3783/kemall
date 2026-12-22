package com.kemall.trade.order.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 订单商品明细 PO（trade_order_item）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("trade_order_item")
public class TradeOrderItemPO extends BasePO {

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    private Long spuId;

    private Long skuId;

    private String productName;

    private String skuName;

    private String skuSpecJson;

    private String mainImage;

    private Long quantity;

    private Long refundedQuantity;

    private Long refundingQuantity;

    /** 售后占用数量（active 售后单预留，未进退款） */
    private Long afterSaleLockedQuantity;

    private Long unitPrice;

    private Long originalAmount;

    private Long discountAmount;

    private Long payableAmount;

    private Long refundedAmount;

    private Long refundingAmount;

    @TableLogic
    private Integer deleted;
}
