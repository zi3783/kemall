package com.kemall.marketing.calculation.domain.model;

import com.kemall.marketing.activity.domain.model.Activity;
import com.kemall.marketing.activity.domain.model.ActivityRule;
import com.kemall.marketing.activity.domain.model.ActivityScope;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 活动候选目录：一次性预加载的活动 + 规则 + 范围，按活动归组，避免计算期 N+1。
 */
public final class ActivityCatalog {

    /**
     * 单个活动及其当前发布版本的规则与范围。
     */
    public record Candidate(Activity activity, List<ActivityRule> rules, Map<Long, List<ActivityScope>> scopesByRuleId) {

        public List<ActivityScope> scopesOf(Long ruleId) {
            return scopesByRuleId.getOrDefault(ruleId, List.of());
        }
    }

    private final List<Candidate> candidates;

    private ActivityCatalog(List<Candidate> candidates) {
        this.candidates = candidates;
    }

    public static ActivityCatalog empty() {
        return new ActivityCatalog(List.of());
    }

    /**
     * 组装候选目录：规则与范围按 (activityId, ruleVersion) 精确过滤到活动当前发布版本。
     */
    public static ActivityCatalog of(List<Activity> activities, List<ActivityRule> rules, List<ActivityScope> scopes) {
        if (activities == null || activities.isEmpty()) {
            return empty();
        }
        List<Candidate> candidates = new ArrayList<>(activities.size());
        for (Activity activity : activities) {
            List<ActivityRule> activityRules = rules.stream()
                    .filter(r -> r.getActivityId().equals(activity.getId())
                            && r.getRuleVersion() == activity.getRuleVersion())
                    .toList();
            if (activityRules.isEmpty()) {
                continue;
            }
            Map<Long, List<ActivityScope>> scopesByRuleId = scopes.stream()
                    .filter(s -> s.getActivityId().equals(activity.getId())
                            && s.getRuleVersion() == activity.getRuleVersion())
                    .collect(Collectors.groupingBy(ActivityScope::getRuleId));
            candidates.add(new Candidate(activity, activityRules, scopesByRuleId));
        }
        return new ActivityCatalog(candidates);
    }

    public boolean isEmpty() {
        return candidates.isEmpty();
    }

    /**
     * 返回适用于指定店铺的候选：店铺活动优先，其次租户级（shop_id=0）活动。
     */
    public List<Candidate> candidatesFor(long shopId) {
        List<Candidate> result = new ArrayList<>();
        for (Candidate candidate : candidates) {
            if (candidate.activity().getShopId() == shopId) {
                result.add(candidate);
            }
        }
        if (shopId != 0L) {
            for (Candidate candidate : candidates) {
                if (candidate.activity().getShopId() == 0L) {
                    result.add(candidate);
                }
            }
        }
        return result;
    }
}
