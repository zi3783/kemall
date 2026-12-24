package com.kemall.marketing.coupon.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 操作人类型（coupon_operation.operator_type、coupon_use_log.operator_type）。
 *
 * <pre>
 * 1 USER 用户
 * 2 SHOP 商家
 * 3 SYSTEM 系统
 * 4 PLATFORM_ADMIN 平台管理员
 * </pre>
 */
public enum OperatorType {

    /** 用户 */
    USER(1),

    /** 商家 */
    SHOP(2),

    /** 系统 */
    SYSTEM(3),

    /** 平台管理员 */
    PLATFORM_ADMIN(4),
    ;

    private final int code;

    OperatorType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isSystem() {
        return this == SYSTEM;
    }

    public static OperatorType fromCode(Integer code) {
        if (code != null) {
            for (OperatorType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.COUPON_OPERATION_STATUS_INVALID,
                Map.of("operatorType", String.valueOf(code)));
    }
}
