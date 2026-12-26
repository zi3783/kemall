package com.kemall.marketing.calculation.domain.service;

import org.springframework.stereotype.Component;

/**
 * 叠加裁决器：决定活动与优惠券是否同时生效。
 *
 * <p>双方均 stackable=1 才叠加；否则比较优惠金额取较大者（相等时取券，因券由用户主动选择）。</p>
 */
@Component
public class StackingResolver {

    /**
     * 裁决结果。
     */
    public record Decision(boolean keepActivity, boolean keepCoupon, boolean stacked) {
    }

    public Decision resolve(long activityDiscount, long couponDiscount,
                            boolean activityStackable, boolean couponStackable) {
        boolean hasActivity = activityDiscount > 0;
        boolean hasCoupon = couponDiscount > 0;
        if (!hasActivity && !hasCoupon) {
            return new Decision(false, false, false);
        }
        if (!hasActivity) {
            return new Decision(false, true, false);
        }
        if (!hasCoupon) {
            return new Decision(true, false, false);
        }
        if (activityStackable && couponStackable) {
            return new Decision(true, true, true);
        }
        if (couponDiscount >= activityDiscount) {
            return new Decision(false, true, false);
        }
        return new Decision(true, false, false);
    }
}
