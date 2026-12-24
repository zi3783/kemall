package com.kemall.marketing.usage.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 营销权益类型（promotion_usage.promotion_type）。
 *
 * <pre>
 * 1 ACTIVITY 营销活动：promotion_id = marketing_activity.id
 * 2 COUPON 优惠券：promotion_id = user_coupon.id
 * </pre>
 *
 * <p>promotion_id 为多态引用，无外键约束，由应用层校验目标存在性。</p>
 */
public enum PromotionType {

    /** 营销活动 */
    ACTIVITY(1),

    /** 优惠券 */
    COUPON(2),
    ;

    private final int code;

    PromotionType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isActivity() {
        return this == ACTIVITY;
    }

    public boolean isCoupon() {
        return this == COUPON;
    }

    public static PromotionType fromCode(Integer code) {
        if (code != null) {
            for (PromotionType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.PROMOTION_TYPE_INVALID,
                Map.of("promotionType", String.valueOf(code)));
    }
}
