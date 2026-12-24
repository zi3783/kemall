package com.kemall.marketing.usage.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 营销权益使用状态（promotion_usage.status）。
 *
 * <pre>
 * 1 LOCKED 锁定：下单时锁定权益
 * 2 CONFIRMED 确认使用：订单支付完成后确认
 * 3 RELEASED 释放：订单取消时释放
 * </pre>
 */
public enum PromotionUsageStatus {

    /** 锁定 */
    LOCKED(1),

    /** 确认使用 */
    CONFIRMED(2),

    /** 释放 */
    RELEASED(3),
    ;

    private final int code;

    PromotionUsageStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isLocked() {
        return this == LOCKED;
    }

    public boolean isConfirmed() {
        return this == CONFIRMED;
    }

    public boolean isReleased() {
        return this == RELEASED;
    }

    public static PromotionUsageStatus fromCode(Integer code) {
        if (code != null) {
            for (PromotionUsageStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.PROMOTION_USAGE_STATUS_INVALID,
                Map.of("usageStatus", String.valueOf(code)));
    }
}
