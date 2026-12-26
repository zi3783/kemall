package com.kemall.marketing.calculation.domain.model;

import com.kemall.marketing.coupon.domain.model.CouponTemplate;
import com.kemall.marketing.coupon.domain.model.CouponTemplateScope;
import com.kemall.marketing.coupon.domain.model.UserCoupon;

import java.util.List;

/**
 * 优惠券计算上下文：用户券 + 模板 + 模板适用范围。
 */
public record CouponContext(UserCoupon coupon, CouponTemplate template, List<CouponTemplateScope> scopes) {
}
