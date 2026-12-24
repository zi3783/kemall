package com.kemall.marketing.coupon.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 用户优惠券状态（user_coupon.status）。
 *
 * <pre>
 * 0 UNUSED 未使用：可锁定（下单占用）、可过期、可撤销
 * 1 LOCKED 已锁定：被某订单锁定，可核销、可释放、可过期、可撤销
 * 2 USED 已使用：终态，订单核销完成
 * 3 EXPIRED 已过期：终态，valid_end_at 到达
 * 4 REVOKED 已撤销：终态，模板取消或运营撤销
 * </pre>
 */
public enum UserCouponStatus {

    /** 未使用 */
    UNUSED(0),

    /** 已锁定 */
    LOCKED(1),

    /** 已使用（终态） */
    USED(2),

    /** 已过期（终态） */
    EXPIRED(3),

    /** 已撤销（终态） */
    REVOKED(4),
    ;

    private final int code;

    UserCouponStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isUnused() {
        return this == UNUSED;
    }

    public boolean isLocked() {
        return this == LOCKED;
    }

    public boolean isTerminal() {
        return this == USED || this == EXPIRED || this == REVOKED;
    }

    public static UserCouponStatus fromCode(Integer code) {
        if (code != null) {
            for (UserCouponStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.USER_COUPON_STATUS_INVALID,
                Map.of("couponStatus", String.valueOf(code)));
    }
}
