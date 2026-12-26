package com.kemall.marketing.activity.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.marketing.activity.domain.model.ActivityScope;
import com.kemall.marketing.activity.domain.model.IncludeFlag;
import com.kemall.marketing.activity.domain.model.ScopeType;
import com.kemall.marketing.activity.domain.repository.ActivityScopeRepository;
import com.kemall.marketing.activity.infrastructure.persistence.entity.ActivityScopePO;
import com.kemall.marketing.activity.infrastructure.persistence.mapper.ActivityScopeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;

/**
 * 活动规则适用范围仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class ActivityScopeRepositoryImpl implements ActivityScopeRepository {

    private final ActivityScopeMapper scopeMapper;

    @Override
    public void save(ActivityScope scope) {
        ActivityScopePO po = toPO(scope);
        po.setId(scope.getId() == null ? IdWorker.getId() : scope.getId());
        scopeMapper.insert(po);
        scope.setId(po.getId());
        scope.setCreatedAt(po.getCreatedAt());
    }

    @Override
    public void batchSave(List<ActivityScope> scopes) {
        if (scopes == null || scopes.isEmpty()) {
            return;
        }
        List<ActivityScopePO> pos = scopes.stream()
                .sorted(Comparator.comparing(ActivityScope::getRuleId, Comparator.nullsLast(Long::compareTo)))
                .map(s -> {
                    ActivityScopePO po = toPO(s);
                    po.setId(s.getId() == null ? IdWorker.getId() : s.getId());
                    s.setId(po.getId());
                    return po;
                })
                .toList();
        scopeMapper.batchInsert(pos);
    }

    @Override
    public List<ActivityScope> findByVersion(long tenantId, long activityId, int ruleVersion) {
        return scopeMapper.findByVersion(tenantId, activityId, ruleVersion)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<ActivityScope> findByRuleId(long tenantId, long ruleId) {
        return scopeMapper.findByRuleId(tenantId, ruleId)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<ActivityScope> findByActivityIds(long tenantId, java.util.Collection<Long> activityIds,
                                                 java.util.Collection<Integer> ruleVersions) {
        if (activityIds == null || activityIds.isEmpty()) {
            return List.of();
        }
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ActivityScopePO> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<>();
        wrapper.eq(ActivityScopePO::getTenantId, tenantId)
                .in(ActivityScopePO::getActivityId, activityIds);
        if (ruleVersions != null && !ruleVersions.isEmpty()) {
            wrapper.in(ActivityScopePO::getRuleVersion, ruleVersions);
        }
        wrapper.orderByAsc(ActivityScopePO::getId);
        return scopeMapper.selectList(wrapper).stream().map(this::toDomain).toList();
    }

    @Override
    public void replaceByRuleId(long tenantId, long ruleId, List<ActivityScope> scopes) {
        scopeMapper.deleteByRuleId(tenantId, ruleId);
        if (scopes != null && !scopes.isEmpty()) {
            batchSave(scopes);
        }
    }

    @Override
    public void deleteByVersion(long tenantId, long activityId, int ruleVersion) {
        scopeMapper.deleteByVersion(tenantId, activityId, ruleVersion);
    }

    private ActivityScopePO toPO(ActivityScope scope) {
        ActivityScopePO po = new ActivityScopePO();
        po.setId(scope.getId());
        po.setTenantId(scope.getTenantId());
        po.setShopId(scope.getShopId());
        po.setActivityId(scope.getActivityId());
        po.setRuleVersion(scope.getRuleVersion());
        po.setRuleId(scope.getRuleId());
        po.setScopeType(scope.getScopeType() == null ? null : scope.getScopeType().code());
        po.setTargetId(scope.getTargetId());
        po.setIncludeFlag(scope.isInclude() ? 1 : 0);
        po.setCreatedAt(scope.getCreatedAt());
        return po;
    }

    private ActivityScope toDomain(ActivityScopePO po) {
        if (po == null) {
            return null;
        }
        return ActivityScope.builder()
                .id(po.getId())
                .tenantId(nz(po.getTenantId()))
                .shopId(nz(po.getShopId()))
                .activityId(nz(po.getActivityId()))
                .ruleVersion(po.getRuleVersion() == null ? 0 : po.getRuleVersion())
                .ruleId(po.getRuleId())
                .scopeType(ScopeType.fromCode(po.getScopeType()))
                .targetId(nz(po.getTargetId()))
                .include(po.getIncludeFlag() != null && po.getIncludeFlag() == 1)
                .createdAt(po.getCreatedAt())
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
