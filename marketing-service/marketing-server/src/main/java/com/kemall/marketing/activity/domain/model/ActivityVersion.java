package com.kemall.marketing.activity.domain.model;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 活动规则版本。
 *
 * <p>同一活动同时只允许一个 DRAFT 版本；PUBLISHED 版本数据不可变。</p>
 */
@Data
@Builder
public class ActivityVersion {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long activityId;

    private int ruleVersion;

    private ActivityVersionStatus status;

    /** 发布时完整规则快照（JSON），可选 */
    private String versionSnapshot;

    private LocalDateTime publishedAt;

    private Long publishedBy;

    private LocalDateTime retiredAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public boolean isDraft() {
        return status == ActivityVersionStatus.DRAFT;
    }

    public boolean isPublished() {
        return status == ActivityVersionStatus.PUBLISHED;
    }
}
