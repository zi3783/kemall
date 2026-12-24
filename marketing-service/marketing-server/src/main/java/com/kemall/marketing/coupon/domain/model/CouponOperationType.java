package com.kemall.marketing.coupon.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 优惠券操作类型（coupon_operation.operation_type）。
 *
 * <pre>
 * 1 LOCK 锁定：下单时占用优惠券
 * 2 USE 核销：订单支付完成后核销
 * 3 UNLOCK 释放：订单取消时释放锁定
 * 4 REVOKE 撤销：模板取消或运营撤销
 * </pre>
 */
public enum CouponOperationType {

    /** 锁定 */
    LOCK(1),

    /** 核销 */
    USE(2),

    /** 释放 */
    UNLOCK(3),

    /** 撤销 */
    REVOKE(4),
    ;

    private final int code;

    CouponOperationType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isLock() {
        return this == LOCK;
    }

    public boolean isUse() {
        return this == USE;
    }

    public boolean isUnlock() {
        return this == UNLOCK;
    }

    public boolean isRevoke() {
        return this == REVOKE;
    }

    public static CouponOperationType fromCode(Integer code) {
        if (code != null) {
            for (CouponOperationType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.COUPON_OPERATION_STATUS_INVALID,
                Map.of("operationType", String.valueOf(code)));
    }
}
