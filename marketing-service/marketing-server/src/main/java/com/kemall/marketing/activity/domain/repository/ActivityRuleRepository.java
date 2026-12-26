package com.kemall.marketing.activity.domain.repository;

import com.kemall.marketing.activity.domain.model.ActivityRule;

import java.util.List;

/**
 * 活动规则仓储端口。
 */
public interface ActivityRuleRepository {

    void save(ActivityRule rule);

    void batchSave(List<ActivityRule> rules);

    List<ActivityRule> findByVersion(long tenantId, long activityId, int ruleVersion);

    /**
     * 批量按活动 + 版本加载规则（营销计算预加载，避免 N+1）。
     */
    List<ActivityRule> findByActivityIds(long tenantId, java.util.Collection<Long> activityIds,
                                         java.util.Collection<Integer> ruleVersions);

    /**
     * 全量覆盖：删除版本下所有规则后批量插入新规则。
     */
    void replaceByVersion(long tenantId, long activityId, int ruleVersion, List<ActivityRule> rules);
}
