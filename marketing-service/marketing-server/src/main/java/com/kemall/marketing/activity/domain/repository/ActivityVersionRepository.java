package com.kemall.marketing.activity.domain.repository;

import com.kemall.marketing.activity.domain.model.ActivityVersion;

import java.util.Optional;

/**
 * 活动版本仓储端口。
 */
public interface ActivityVersionRepository {

    void save(ActivityVersion version);

    Optional<ActivityVersion> findByActivityAndVersion(long tenantId, long activityId, int ruleVersion);

    Optional<ActivityVersion> findByActivityAndVersionForUpdate(long tenantId, long activityId, int ruleVersion);

    Optional<ActivityVersion> findDraftVersion(long tenantId, long activityId);

    Optional<ActivityVersion> findPublishedVersion(long tenantId, long activityId);

    /**
     * 当前活动最大版本号，无版本返回 0。
     */
    int maxRuleVersion(long tenantId, long activityId);

    /**
     * 发布：当前 DRAFT 版本置 PUBLISHED。
     */
    void publish(long tenantId, long id, java.time.LocalDateTime publishedAt, Long publishedBy);

    /**
     * 旧 PUBLISHED 版本置 RETIRED。
     */
    void retirePublished(long tenantId, long activityId, java.time.LocalDateTime retiredAt);
}
