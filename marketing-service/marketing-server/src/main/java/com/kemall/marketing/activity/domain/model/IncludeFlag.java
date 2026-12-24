package com.kemall.marketing.activity.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 范围包含/排除标志（activity_scope.include_flag、coupon_template_scope.include_flag）。
 *
 * <pre>
 * 1 INCLUDE 包含
 * 0 EXCLUDE 排除
 * </pre>
 */
public enum IncludeFlag {

    /** 排除 */
    EXCLUDE(0),

    /** 包含 */
    INCLUDE(1),
    ;

    private final int code;

    IncludeFlag(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isInclude() {
        return this == INCLUDE;
    }

    public boolean isExclude() {
        return this == EXCLUDE;
    }

    public static IncludeFlag fromCode(Integer code) {
        if (code != null) {
            for (IncludeFlag flag : values()) {
                if (flag.code == code) {
                    return flag;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_SCOPE_INVALID,
                Map.of("includeFlag", String.valueOf(code)));
    }
}
