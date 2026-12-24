package com.kemall.marketing.coupon.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 优惠券操作审计日志动作类型（coupon_use_log.action_type）。
 *
 * <pre>
 * 1 LOCK 锁定
 * 2 USE 核销
 * 3 UNLOCK 释放
 * 4 REVOKE 撤销
 * 5 EXPIRE 过期
 * </pre>
 *
 * <p>与 {@link CouponOperationType} 取值重叠但多出 EXPIRE（过期由定时任务触发，无对应 operation 记录）。</p>
 */
public enum CouponLogActionType {

    /** 锁定 */
    LOCK(1),

    /** 核销 */
    USE(2),

    /** 释放 */
    UNLOCK(3),

    /** 撤销 */
    REVOKE(4),

    /** 过期 */
    EXPIRE(5),
    ;

    private final int code;

    CouponLogActionType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static CouponLogActionType fromCode(Integer code) {
        if (code != null) {
            for (CouponLogActionType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.COUPON_OPERATION_STATUS_INVALID,
                Map.of("actionType", String.valueOf(code)));
    }
}
