package com.kemall.marketing.activity.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 营销活动类型（marketing_activity.activity_type）。
 *
 * <pre>
 * 1 THRESHOLD_REDUCTION 满减
 * 2 DISCOUNT 折扣
 * </pre>
 */
public enum ActivityType {

    /** 满减 */
    THRESHOLD_REDUCTION(1),

    /** 折扣 */
    DISCOUNT(2),
    ;

    private final int code;

    ActivityType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isThresholdReduction() {
        return this == THRESHOLD_REDUCTION;
    }

    public boolean isDiscount() {
        return this == DISCOUNT;
    }

    public static ActivityType fromCode(Integer code) {
        if (code != null) {
            for (ActivityType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_TYPE_INVALID,
                Map.of("activityType", String.valueOf(code)));
    }
}
