package com.kemall.trace.order.domain.model;

import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 订单商品明细（trade_order_item），TradeOrder 聚合内的实体。
 *
 * <p>承载下单时刻的 SKU 快照（名称/规格/主图），金额单位为分。
 * 不变式：{@code originalAmount == unitPrice * quantity}，
 * {@code payableAmount == originalAmount - discountAmount}，
 * 退款数量/金额不可超出已购数量/应付金额（对应 DDL CHECK）。</p>
 */
public class TradeOrderItem {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    private Long spuId;

    private Long skuId;

    /** 下单时刻商品名称快照 */
    private String productName;

    /** 下单时刻 SKU 名称快照 */
    private String skuName;

    /** 下单时刻 SKU 规格快照（JSON） */
    private String skuSpecJson;

    /** 下单时刻主图快照 */
    private String mainImage;

    /** 购买数量 */
    private Long quantity;

    /** 已退款数量 */
    private Long refundedQuantity;

    /** 退款处理中数量（退款预占，与 refundedQuantity 合计不可超 quantity） */
    private Long refundingQuantity;

    /** 单价（分） */
    private Long unitPrice;

    /** 原价小计（分）= unitPrice * quantity */
    private Long originalAmount;

    /** 优惠分摊（分） */
    private Long discountAmount;

    /** 应付小计（分）= originalAmount - discountAmount */
    private Long payableAmount;

    /** 已退款金额（分） */
    private Long refundedAmount;

    /** 退款处理中金额（分），与 refundedAmount 合计不可超 payableAmount */
    private Long refundingAmount;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 创建明细：校验数量/单价并按规则推导原价与应付小计。
     */
    public static TradeOrderItem create(Long id, Long tenantId, Long shopId, Long orderId,
                                        Long spuId, Long skuId, String productName, String skuName,
                                        String skuSpecJson, String mainImage,
                                        long quantity, long unitPrice, long discountAmount) {
        if (quantity <= 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("skuId", String.valueOf(skuId), "rule", "quantity must be positive"));
        }
        if (unitPrice < 0 || discountAmount < 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("skuId", String.valueOf(skuId), "rule", "amount must be >= 0"));
        }
        long originalAmount = unitPrice * quantity;
        long payableAmount = originalAmount - discountAmount;
        if (payableAmount < 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("skuId", String.valueOf(skuId), "rule", "discount exceeds original"));
        }
        TradeOrderItem item = new TradeOrderItem();
        item.id = id;
        item.tenantId = tenantId;
        item.shopId = shopId;
        item.orderId = orderId;
        item.spuId = spuId;
        item.skuId = skuId;
        item.productName = productName;
        item.skuName = skuName;
        item.skuSpecJson = skuSpecJson;
        item.mainImage = mainImage;
        item.quantity = quantity;
        item.refundedQuantity = 0L;
        item.refundingQuantity = 0L;
        item.unitPrice = unitPrice;
        item.originalAmount = originalAmount;
        item.discountAmount = discountAmount;
        item.payableAmount = payableAmount;
        item.refundedAmount = 0L;
        item.refundingAmount = 0L;
        return item;
    }

    /**
     * 持久化重建：完整恢复含退款累计字段（create 会重置退款字段，不可用于重建）。
     */
    public static TradeOrderItem restore(Long id, Long tenantId, Long shopId, Long orderId,
                                         Long spuId, Long skuId, String productName, String skuName,
                                         String skuSpecJson, String mainImage,
                                         Long quantity, Long refundedQuantity, Long refundingQuantity,
                                         Long unitPrice, Long originalAmount, Long discountAmount,
                                         Long payableAmount, Long refundedAmount, Long refundingAmount) {
        TradeOrderItem item = new TradeOrderItem();
        item.id = id;
        item.tenantId = tenantId;
        item.shopId = shopId;
        item.orderId = orderId;
        item.spuId = spuId;
        item.skuId = skuId;
        item.productName = productName;
        item.skuName = skuName;
        item.skuSpecJson = skuSpecJson;
        item.mainImage = mainImage;
        item.quantity = quantity == null ? 0L : quantity;
        item.refundedQuantity = refundedQuantity == null ? 0L : refundedQuantity;
        item.refundingQuantity = refundingQuantity == null ? 0L : refundingQuantity;
        item.unitPrice = unitPrice == null ? 0L : unitPrice;
        item.originalAmount = originalAmount == null ? 0L : originalAmount;
        item.discountAmount = discountAmount == null ? 0L : discountAmount;
        item.payableAmount = payableAmount == null ? 0L : payableAmount;
        item.refundedAmount = refundedAmount == null ? 0L : refundedAmount;
        item.refundingAmount = refundingAmount == null ? 0L : refundingAmount;
        return item;
    }

    /**
     * 退款入账：数量与金额同步累加，不可超出已购范围。
     */
    public void applyRefund(long refundQuantity, long refundAmount) {
        if (refundQuantity < 0 || refundAmount < 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID);
        }
        if (refundedQuantity + refundQuantity > quantity
                || refundedAmount + refundAmount > payableAmount) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_EXCEED_LIMIT,
                    Map.of("skuId", String.valueOf(skuId)));
        }
        this.refundedQuantity += refundQuantity;
        this.refundedAmount += refundAmount;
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

    public Long getSpuId() {
        return spuId;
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

    public String getSkuSpecJson() {
        return skuSpecJson;
    }

    public String getMainImage() {
        return mainImage;
    }

    public Long getQuantity() {
        return quantity;
    }

    public Long getRefundedQuantity() {
        return refundedQuantity;
    }

    public Long getRefundingQuantity() {
        return refundingQuantity;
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

    public Long getPayableAmount() {
        return payableAmount;
    }

    public Long getRefundedAmount() {
        return refundedAmount;
    }

    public Long getRefundingAmount() {
        return refundingAmount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
