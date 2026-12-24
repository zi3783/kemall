package com.kemall.marketing.coupon.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 优惠券类型（coupon_template.coupon_type）。
 *
 * <pre>
 * 1 FIXED 直减券：threshold_amount = 0，discount_amount > 0，discount_rate = 0
 * 2 THRESHOLD 满减券：threshold_amount > 0，discount_amount > 0，discount_rate = 0
 * 3 DISCOUNT 折扣券：discount_rate > 0 且 < 10000，discount_amount = 0
 * </pre>
 */
public enum CouponType {

    /** 直减券 */
    FIXED(1),

    /** 满减券 */
    THRESHOLD(2),

    /** 折扣券 */
    DISCOUNT(3),
    ;

    private final int code;

    CouponType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isFixed() {
        return this == FIXED;
    }

    public boolean isThreshold() {
        return this == THRESHOLD;
    }

    public boolean isDiscount() {
        return this == DISCOUNT;
    }

    public static CouponType fromCode(Integer code) {
        if (code != null) {
            for (CouponType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_TYPE_INVALID,
                Map.of("couponType", String.valueOf(code)));
    }
}
