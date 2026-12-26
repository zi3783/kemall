package com.kemall.marketing.activity.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.marketing.activity.domain.model.ActivityRule;
import com.kemall.marketing.activity.domain.model.RuleType;
import com.kemall.marketing.activity.domain.repository.ActivityRuleRepository;
import com.kemall.marketing.activity.infrastructure.persistence.entity.ActivityRulePO;
import com.kemall.marketing.activity.infrastructure.persistence.mapper.ActivityRuleMapper;
import com.kemall.marketing.activity.infrastructure.persistence.mapper.ActivityScopeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;

/**
 * 活动规则仓储实现。
 *
 * <p>全量覆盖策略：先删除版本下所有规则与关联范围，再按 priority 升序批量插入新规则，
 * 避免死锁（固定加锁顺序：scope → rule）。</p>
 */
@Repository
@RequiredArgsConstructor
public class ActivityRuleRepositoryImpl implements ActivityRuleRepository {

    private final ActivityRuleMapper ruleMapper;
    private final ActivityScopeMapper scopeMapper;

    @Override
    public void save(ActivityRule rule) {
        ActivityRulePO po = toPO(rule);
        po.setId(rule.getId() == null ? IdWorker.getId() : rule.getId());
        ruleMapper.insert(po);
        rule.setId(po.getId());
        rule.setCreatedAt(po.getCreatedAt());
    }

    @Override
    public void batchSave(List<ActivityRule> rules) {
        if (rules == null || rules.isEmpty()) {
            return;
        }
        List<ActivityRulePO> pos = rules.stream()
                .sorted(Comparator.comparingInt(ActivityRule::getPriority))
                .map(r -> {
                    ActivityRulePO po = toPO(r);
                    po.setId(r.getId() == null ? IdWorker.getId() : r.getId());
                    r.setId(po.getId());
                    return po;
                })
                .toList();
        ruleMapper.batchInsert(pos);
    }

    @Override
    public List<ActivityRule> findByVersion(long tenantId, long activityId, int ruleVersion) {
        return ruleMapper.findByVersion(tenantId, activityId, ruleVersion)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<ActivityRule> findByActivityIds(long tenantId, java.util.Collection<Long> activityIds,
                                                java.util.Collection<Integer> ruleVersions) {
        if (activityIds == null || activityIds.isEmpty()) {
            return List.of();
        }
        com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ActivityRulePO> wrapper =
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<>();
        wrapper.eq(ActivityRulePO::getTenantId, tenantId)
                .in(ActivityRulePO::getActivityId, activityIds);
        if (ruleVersions != null && !ruleVersions.isEmpty()) {
            wrapper.in(ActivityRulePO::getRuleVersion, ruleVersions);
        }
        wrapper.orderByAsc(ActivityRulePO::getPriority).orderByAsc(ActivityRulePO::getId);
        return ruleMapper.selectList(wrapper).stream().map(this::toDomain).toList();
    }

    @Override
    public void replaceByVersion(long tenantId, long activityId, int ruleVersion, List<ActivityRule> rules) {
        // 先删范围，再删规则，最后批量插入新规则（固定顺序防死锁）
        scopeMapper.deleteByVersion(tenantId, activityId, ruleVersion);
        ruleMapper.deleteByVersion(tenantId, activityId, ruleVersion);
        if (rules != null && !rules.isEmpty()) {
            batchSave(rules);
        }
    }

    private ActivityRulePO toPO(ActivityRule rule) {
        ActivityRulePO po = new ActivityRulePO();
        po.setId(rule.getId());
        po.setTenantId(rule.getTenantId());
        po.setShopId(rule.getShopId());
        po.setActivityId(rule.getActivityId());
        po.setRuleVersion(rule.getRuleVersion());
        po.setRuleType(rule.getRuleType() == null ? null : rule.getRuleType().code());
        po.setThresholdAmount(rule.getThresholdAmount());
        po.setDiscountAmount(rule.getDiscountAmount());
        po.setDiscountRate(rule.getDiscountRate());
        po.setMaxDiscountAmount(rule.getMaxDiscountAmount());
        po.setPriority(rule.getPriority());
        po.setCreatedAt(rule.getCreatedAt());
        return po;
    }

    private ActivityRule toDomain(ActivityRulePO po) {
        if (po == null) {
            return null;
        }
        return ActivityRule.builder()
                .id(po.getId())
                .tenantId(nz(po.getTenantId()))
                .shopId(nz(po.getShopId()))
                .activityId(nz(po.getActivityId()))
                .ruleVersion(po.getRuleVersion() == null ? 0 : po.getRuleVersion())
                .ruleType(RuleType.fromCode(po.getRuleType()))
                .thresholdAmount(nz(po.getThresholdAmount()))
                .discountAmount(nz(po.getDiscountAmount()))
                .discountRate(po.getDiscountRate() == null ? 0 : po.getDiscountRate())
                .maxDiscountAmount(nz(po.getMaxDiscountAmount()))
                .priority(po.getPriority() == null ? 0 : po.getPriority())
                .createdAt(po.getCreatedAt())
                .build();
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}
