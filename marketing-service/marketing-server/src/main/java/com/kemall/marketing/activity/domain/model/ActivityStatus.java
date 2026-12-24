package com.kemall.marketing.activity.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 营销活动状态（marketing_activity.status）。
 *
 * <pre>
 * 0 DRAFT 草稿：可编辑、可发布、可取消
 * 1 PENDING 待开始：已发布且未到开始时间，可暂停、可取消
 * 2 ACTIVE 进行中：已到开始时间，可暂停、可结束
 * 3 PAUSED 暂停：可恢复（回到 PENDING 或 ACTIVE）、可取消
 * 4 ENDED 结束：终态，活动结束时间到达或手动结束
 * 5 CANCELED 取消：终态
 * </pre>
 */
public enum ActivityStatus {

    /** 草稿 */
    DRAFT(0),

    /** 待开始 */
    PENDING(1),

    /** 进行中 */
    ACTIVE(2),

    /** 暂停 */
    PAUSED(3),

    /** 结束（终态） */
    ENDED(4),

    /** 取消（终态） */
    CANCELED(5),
    ;

    private final int code;

    ActivityStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isDraft() {
        return this == DRAFT;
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

    public static ActivityStatus fromCode(Integer code) {
        if (code != null) {
            for (ActivityStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_STATUS_INVALID,
                Map.of("status", String.valueOf(code)));
    }
}
