package com.kemall.trade.order.domain.model;

import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;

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

    /** 售后占用数量（active 售后单已预留未进退款，由售后 RPC 维护，订单更新不覆盖） */
    private Long afterSaleLockedQuantity;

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
        // 退款处理中接力扣减：售后退款先冲销 refunding，剩余部分（取消退款等非售后链路
        // refunding 为 0）直接入已退；避免同一数量既算处理中又算已退而重复占用
        long refundingQty = nz(refundingQuantity);
        this.refundingQuantity = refundingQty - Math.min(refundQuantity, refundingQty);
        long refundingAmt = nz(refundingAmount);
        this.refundingAmount = refundingAmt - Math.min(refundAmount, refundingAmt);
        this.refundedQuantity += refundQuantity;
        this.refundedAmount += refundAmount;
    }

    /**
     * 可售后余量 = 购买数量 - 已退款 - 退款处理中 - 售后占用。
     */
    public long afterSaleAvailableQuantity() {
        long locked = afterSaleLockedQuantity == null ? 0L : afterSaleLockedQuantity;
        return quantity - refundedQuantity - refundingQuantity - locked;
    }

    /**
     * 预留售后数量：校验余量后累加占用（须在明细行锁内调用）。
     */
    public void lockAfterSale(long lockQuantity) {
        if (lockQuantity <= 0 || lockQuantity > afterSaleAvailableQuantity()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_EXCEED_LIMIT,
                    Map.of("skuId", String.valueOf(skuId),
                            "available", afterSaleAvailableQuantity(),
                            "requested", lockQuantity));
        }
        this.afterSaleLockedQuantity = (afterSaleLockedQuantity == null ? 0L
                : afterSaleLockedQuantity) + lockQuantity;
    }

    /**
     * 释放售后数量：占用回退（须在明细行锁内调用）。
     */
    public void releaseAfterSale(long releaseQuantity) {
        long locked = afterSaleLockedQuantity == null ? 0L : afterSaleLockedQuantity;
        if (releaseQuantity < 0 || releaseQuantity > locked) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_ITEM_INVALID,
                    Map.of("skuId", String.valueOf(skuId),
                            "locked", locked, "release", releaseQuantity));
        }
        this.afterSaleLockedQuantity = locked - releaseQuantity;
    }

    /**
     * 售后退款发起：售后占用 → 退款处理中（数量与金额接替，须在明细行锁内调用）。
     *
     * <p>只搬运实际仍在占用的部分（容忍取消退款等无售后占用场景）；搬运后
     * 可售后余量不变——占用只是从「已申请未退款」移动到「退款处理中」，
     * 不会像原先那样被 locked 与 refunded 双重扣减。</p>
     *
     * @return 实际搬运数量
     */
    public long moveAfterSaleToRefunding(long quantity, long amount) {
        if (quantity <= 0) {
            return 0L;
        }
        long locked = nz(afterSaleLockedQuantity);
        long movedQty = Math.min(quantity, locked);
        if (movedQty <= 0) {
            return 0L;
        }
        // 数量未足额搬运时按比例折算金额（整除，余数留在剩余占用中）
        long movedAmount = movedQty == quantity ? Math.max(0L, amount)
                : Math.max(0L, amount) * movedQty / quantity;
        this.afterSaleLockedQuantity = locked - movedQty;
        this.refundingQuantity = nz(refundingQuantity) + movedQty;
        this.refundingAmount = nz(refundingAmount) + movedAmount;
        return movedQty;
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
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

    public Long getAfterSaleLockedQuantity() {
        return afterSaleLockedQuantity;
    }

    public void setAfterSaleLockedQuantity(Long afterSaleLockedQuantity) {
        this.afterSaleLockedQuantity = afterSaleLockedQuantity;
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
