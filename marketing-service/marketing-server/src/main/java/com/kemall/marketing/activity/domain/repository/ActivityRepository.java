package com.kemall.marketing.activity.domain.repository;

import com.kemall.marketing.activity.domain.model.Activity;
import com.kemall.marketing.activity.domain.model.ActivityStatus;

import java.util.List;
import java.util.Optional;

/**
 * 活动仓储端口。
 */
public interface ActivityRepository {

    void save(Activity activity);

    void update(Activity activity);

    Optional<Activity> findByActivityNo(long tenantId, long shopId, String activityNo);

    Optional<Activity> findByActivityNoForUpdate(long tenantId, long shopId, String activityNo);

    /**
     * 发布：更新 rule_version 与状态。
     */
    void publish(long tenantId, long shopId, long id, int ruleVersion, ActivityStatus status);

    /**
     * 状态条件迁移：仅当当前状态在 expectedStatuses 内才更新，失败抛 409。
     */
    void updateStatus(long tenantId, long shopId, long id,
                      ActivityStatus targetStatus, ActivityStatus... expectedStatuses);

    /**
     * 分页查询（created_at 倒序）。
     */
    List<Activity> page(ActivityQuery query, int offset, int limit);

    long count(ActivityQuery query);

    /**
     * 查询生效中的活动候选（status=ACTIVE、时间生效、已发布版本、店铺命中）。
     */
    List<Activity> findActiveCandidates(long tenantId, java.util.Collection<Long> shopIds,
                                        java.time.LocalDateTime at);
}
