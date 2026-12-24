package com.kemall.marketing.activity.domain.repository;

import com.kemall.marketing.activity.domain.model.Activity;
import com.kemall.marketing.activity.domain.model.ActivityStatus;
import com.kemall.marketing.activity.domain.model.ActivityType;

/**
 * 活动查询条件。
 */
public record ActivityQuery(
        Long tenantId,
        Long shopId,
        ActivityType activityType,
        ActivityStatus status,
        String activityName
) {
}
