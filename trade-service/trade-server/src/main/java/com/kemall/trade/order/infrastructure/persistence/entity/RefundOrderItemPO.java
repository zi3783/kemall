package com.kemall.trade.order.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 退款商品明细 PO（refund_order_item）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("refund_order_item")
public class RefundOrderItemPO extends BasePO {

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    private Long refundOrderId;

    private Long orderItemId;

    private Long skuId;

    private String productName;

    private String skuName;

    private Long refundQuantity;

    private Long unitPrice;

    private Long originalAmount;

    private Long discountAmount;

    private Long refundAmount;
}
