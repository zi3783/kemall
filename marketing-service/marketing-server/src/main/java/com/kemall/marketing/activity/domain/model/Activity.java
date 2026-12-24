package com.kemall.marketing.activity.domain.model;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 营销活动聚合根。
 */
@Data
@Builder
public class Activity {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private String activityNo;

    private String activityName;

    private ActivityType activityType;

    /** 当前发布规则版本，0表示尚未发布 */
    private int ruleVersion;

    private LocalDateTime startAt;

    private LocalDateTime endAt;

    /** 是否允许与其他营销权益叠加 */
    private boolean stackable;

    private ActivityStatus status;

    private String description;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 是否处于草稿状态。
     */
    public boolean isDraft() {
        return status == ActivityStatus.DRAFT;
    }

    /**
     * 是否已发布（PENDING/ACTIVE/PAUSED 视为已发布）。
     */
    public boolean isPublished() {
        return status == ActivityStatus.PENDING
                || status == ActivityStatus.ACTIVE
                || status == ActivityStatus.PAUSED;
    }

    /**
     * 是否终态。
     */
    public boolean isTerminal() {
        return status == ActivityStatus.ENDED || status == ActivityStatus.CANCELED;
    }
}
