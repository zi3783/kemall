package com.kemall.trace.order.domain.model;

import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;

import java.time.LocalDateTime;

/**
 * 订单优惠分摊（order_discount），TradeOrder 聚合内的实体。
 *
 * <p>promotion_id / coupon_id 为 Marketing 服务跨服务引用，仅作投影；
 * {@code discountType} 取值字典待 Marketing 契约明确后枚举化，暂以 Integer 承载。</p>
 */
public class OrderDiscount {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long orderId;

    /** 明细级优惠时指向 trade_order_item.id，订单级优惠为 null */
    private Long orderItemId;

    /** 优惠类型（字典待 Marketing 契约明确后枚举化） */
    private Integer discountType;

    /** Marketing 服务促销 ID 引用 */
    private Long promotionId;

    /** Marketing 服务优惠券 ID 引用 */
    private Long couponId;

    private String discountName;

    private Long discountAmount;

    /** 分摊明细（JSON，如按 item:skuId 维度的分摊金额表） */
    private String allocationJson;

    private LocalDateTime createdAt;

    public static OrderDiscount create(Long id, Long tenantId, Long shopId, Long orderId,
                                       Long orderItemId, Integer discountType,
                                       Long promotionId, Long couponId,
                                       String discountName, long discountAmount,
                                       String allocationJson) {
        if (discountAmount < 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_AMOUNT_INVALID);
        }
        OrderDiscount discount = new OrderDiscount();
        discount.id = id;
        discount.tenantId = tenantId;
        discount.shopId = shopId;
        discount.orderId = orderId;
        discount.orderItemId = orderItemId;
        discount.discountType = discountType;
        discount.promotionId = promotionId;
        discount.couponId = couponId;
        discount.discountName = discountName;
        discount.discountAmount = discountAmount;
        discount.allocationJson = allocationJson;
        return discount;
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

    public Long getOrderItemId() {
        return orderItemId;
    }

    public Integer getDiscountType() {
        return discountType;
    }

    public Long getPromotionId() {
        return promotionId;
    }

    public Long getCouponId() {
        return couponId;
    }

    public String getDiscountName() {
        return discountName;
    }

    public Long getDiscountAmount() {
        return discountAmount;
    }

    public String getAllocationJson() {
        return allocationJson;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
