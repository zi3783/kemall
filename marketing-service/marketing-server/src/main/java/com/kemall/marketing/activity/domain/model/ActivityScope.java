package com.kemall.marketing.activity.domain.model;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 活动规则适用范围。
 */
@Data
@Builder
public class ActivityScope {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long activityId;

    private int ruleVersion;

    private Long ruleId;

    private ScopeType scopeType;

    private Long targetId;

    private boolean include;

    private LocalDateTime createdAt;
}
