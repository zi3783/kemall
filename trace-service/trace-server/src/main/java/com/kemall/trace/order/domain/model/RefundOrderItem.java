package com.kemall.trace.order.domain.model;

import java.time.LocalDateTime;

/**
 * 退款商品明细（refund_order_item）。
 */
public class RefundOrderItem {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    private Long refundOrderId;

    /** 原订单商品明细 ID（trade_order_item.id） */
    private Long orderItemId;

    private Long skuId;

    private String productName;

    private String skuName;

    /** 本次申请退款数量 */
    private Long refundQuantity;

    /** 原始成交单价 */
    private Long unitPrice;

    /** 原商品金额 = unitPrice × refundQuantity */
    private Long originalAmount;

    /** 本次退款分摊优惠金额 = originalAmount - refundAmount */
    private Long discountAmount;

    /** 本次商品实际退款金额 */
    private Long refundAmount;

    public static RefundOrderItem create(Long id, Long tenantId, Long shopId, Long orderId,
                                         Long orderItemId, Long skuId, String productName, String skuName,
                                         long refundQuantity, long unitPrice, long refundAmount) {
        RefundOrderItem item = new RefundOrderItem();
        item.id = id;
        item.tenantId = tenantId;
        item.shopId = shopId;
        item.orderId = orderId;
        item.orderItemId = orderItemId;
        item.skuId = skuId;
        item.productName = productName;
        item.skuName = skuName;
        item.refundQuantity = refundQuantity;
        item.unitPrice = unitPrice;
        long original = unitPrice * refundQuantity;
        item.originalAmount = original;
        item.refundAmount = refundAmount;
        item.discountAmount = Math.max(0L, original - refundAmount);
        return item;
    }

    public static RefundOrderItem restore(Long id, Long tenantId, Long shopId, Long orderId,
                                          Long refundOrderId, Long orderItemId, Long skuId,
                                          String productName, String skuName, Long refundQuantity,
                                          Long unitPrice, Long originalAmount, Long discountAmount,
                                          Long refundAmount) {
        RefundOrderItem item = new RefundOrderItem();
        item.id = id;
        item.tenantId = tenantId;
        item.shopId = shopId;
        item.orderId = orderId;
        item.refundOrderId = refundOrderId;
        item.orderItemId = orderItemId;
        item.skuId = skuId;
        item.productName = productName;
        item.skuName = skuName;
        item.refundQuantity = refundQuantity;
        item.unitPrice = unitPrice;
        item.originalAmount = originalAmount;
        item.discountAmount = discountAmount;
        item.refundAmount = refundAmount;
        return item;
    }

    void bindRefundOrderId(Long refundOrderId) {
        this.refundOrderId = refundOrderId;
    }

    public Long getId() {
        return id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public Long getShopId() {
        return shopId;
    }

    public Long getOrderId() {
        return orderId;
    }

    public Long getRefundOrderId() {
        return refundOrderId;
    }

    public Long getOrderItemId() {
        return orderItemId;
    }

    public Long getSkuId() {
        return skuId;
    }

    public String getProductName() {
        return productName;
    }

    public String getSkuName() {
        return skuName;
    }

    public Long getRefundQuantity() {
        return refundQuantity;
    }

    public Long getUnitPrice() {
        return unitPrice;
    }

    public Long getOriginalAmount() {
        return originalAmount;
    }

    public Long getDiscountAmount() {
        return discountAmount;
    }

    public Long getRefundAmount() {
        return refundAmount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    private LocalDateTime createdAt;
}
