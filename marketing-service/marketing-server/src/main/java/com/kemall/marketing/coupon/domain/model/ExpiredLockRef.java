package com.kemall.marketing.coupon.domain.model;

/**
 * 锁定过期扫描游标项（仅承载租户、优惠券 ID 与锁定订单组号，避免全字段加载）。
 */
public record ExpiredLockRef(Long tenantId, Long couponId, String lockedOrderNo) {
}
