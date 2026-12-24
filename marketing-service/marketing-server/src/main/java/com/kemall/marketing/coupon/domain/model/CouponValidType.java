package com.kemall.marketing.coupon.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 优惠券有效期类型（coupon_template.valid_type）。
 *
 * <pre>
 * 1 FIXED_PERIOD 固定有效期：valid_start_at、valid_end_at 非空，valid_days 为空
 * 2 AFTER_RECEIVE 领取后N天：valid_days > 0，valid_start_at、valid_end_at 为空
 * </pre>
 */
public enum CouponValidType {

    /** 固定有效期 */
    FIXED_PERIOD(1),

    /** 领取后N天 */
    AFTER_RECEIVE(2),
    ;

    private final int code;

    CouponValidType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isFixedPeriod() {
        return this == FIXED_PERIOD;
    }

    public boolean isAfterReceive() {
        return this == AFTER_RECEIVE;
    }

    public static CouponValidType fromCode(Integer code) {
        if (code != null) {
            for (CouponValidType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_TIME_INVALID,
                Map.of("validType", String.valueOf(code)));
    }
}
