package com.kemall.marketing.coupon.domain.repository;

import com.kemall.marketing.coupon.domain.model.CouponUseLog;

/**
 * 优惠券操作审计日志仓储接口（append-only）。
 */
public interface CouponUseLogRepository {

    void save(CouponUseLog log);
}
