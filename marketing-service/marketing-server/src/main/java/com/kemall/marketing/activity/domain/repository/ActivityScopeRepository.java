package com.kemall.marketing.activity.domain.repository;

import com.kemall.marketing.activity.domain.model.ActivityScope;

import java.util.List;

/**
 * 活动规则适用范围仓储端口。
 */
public interface ActivityScopeRepository {

    void save(ActivityScope scope);

    void batchSave(List<ActivityScope> scopes);

    List<ActivityScope> findByVersion(long tenantId, long activityId, int ruleVersion);

    /**
     * 批量按活动 + 版本加载适用范围（营销计算预加载，避免 N+1）。
     */
    List<ActivityScope> findByActivityIds(long tenantId, java.util.Collection<Long> activityIds,
                                          java.util.Collection<Integer> ruleVersions);

    List<ActivityScope> findByRuleId(long tenantId, long ruleId);

    /**
     * 全量覆盖：删除规则下所有范围后批量插入新范围。
     */
    void replaceByRuleId(long tenantId, long ruleId, List<ActivityScope> scopes);

    /**
     * 按版本删除所有范围（规则全量覆盖时联动）。
     */
    void deleteByVersion(long tenantId, long activityId, int ruleVersion);
}
