package com.kemall.marketing.coupon.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 优惠券模板状态（coupon_template.status）。
 *
 * <pre>
 * 0 DRAFT 草稿：可编辑、可启用、可取消
 * 1 ACTIVE 启用：可领取，可暂停、可结束、可取消
 * 2 PAUSED 暂停：不可领取，可恢复启用、可结束、可取消
 * 3 ENDED 结束：终态，领取结束时间到达或手动结束
 * 4 CANCELED 取消：终态
 * </pre>
 */
public enum CouponTemplateStatus {

    /** 草稿 */
    DRAFT(0),

    /** 启用 */
    ACTIVE(1),

    /** 暂停 */
    PAUSED(2),

    /** 结束（终态） */
    ENDED(3),

    /** 取消（终态） */
    CANCELED(4),
    ;

    private final int code;

    CouponTemplateStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isActive() {
        return this == ACTIVE;
    }

    public boolean isPaused() {
        return this == PAUSED;
    }

    public boolean isTerminal() {
        return this == ENDED || this == CANCELED;
    }

    public static CouponTemplateStatus fromCode(Integer code) {
        if (code != null) {
            for (CouponTemplateStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_STATUS_INVALID,
                Map.of("templateStatus", String.valueOf(code)));
    }
}
