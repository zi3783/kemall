package com.kemall.marketing.activity.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 活动版本状态（activity_version.status）。
 *
 * <pre>
 * 0 DRAFT 编辑中：可修改规则与范围
 * 1 PUBLISHED 已发布：不可变，marketing_activity.rule_version 指向当前发布版本
 * 2 RETIRED 已废弃：历史版本，不再生效
 * </pre>
 */
public enum ActivityVersionStatus {

    /** 编辑中 */
    DRAFT(0),

    /** 已发布（不可变） */
    PUBLISHED(1),

    /** 已废弃 */
    RETIRED(2),
    ;

    private final int code;

    ActivityVersionStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isPublished() {
        return this == PUBLISHED;
    }

    public boolean isRetired() {
        return this == RETIRED;
    }

    public static ActivityVersionStatus fromCode(Integer code) {
        if (code != null) {
            for (ActivityVersionStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.ACTIVITY_VERSION_STATUS_INVALID,
                Map.of("versionStatus", String.valueOf(code)));
    }
}
