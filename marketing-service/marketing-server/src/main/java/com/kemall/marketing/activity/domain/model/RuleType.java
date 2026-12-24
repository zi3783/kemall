package com.kemall.marketing.activity.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 活动规则类型（activity_rule.rule_type）。
 *
 * <pre>
 * 1 THRESHOLD_REDUCTION 满减：discount_amount > 0，discount_rate = 0
 * 2 DISCOUNT 折扣：discount_rate > 0 且 < 10000，discount_amount = 0
 * </pre>
 *
 * <p>取值与 {@link ActivityType} 一致，但语义归属规则层，独立定义避免耦合。</p>
 */
public enum RuleType {

    /** 满减 */
    THRESHOLD_REDUCTION(1),

    /** 折扣 */
    DISCOUNT(2),
    ;

    private final int code;

    RuleType(int code) {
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

    public static RuleType fromCode(Integer code) {
        if (code != null) {
            for (RuleType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_RULE_INVALID,
                Map.of("ruleType", String.valueOf(code)));
    }
}
