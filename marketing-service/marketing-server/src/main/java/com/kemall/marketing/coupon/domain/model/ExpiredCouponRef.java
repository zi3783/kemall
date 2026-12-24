package com.kemall.marketing.coupon.domain.model;

/**
 * 过期扫描游标项（仅承载租户与优惠券 ID，避免扫描时全字段加载）。
 */
public record ExpiredCouponRef(Long tenantId, Long couponId) {
}
