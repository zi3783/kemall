package com.kemall.marketing.calculation.domain.service;

import com.kemall.marketing.activity.domain.model.ActivityScope;
import com.kemall.marketing.activity.domain.model.ScopeType;
import com.kemall.marketing.calculation.domain.model.CalculationInputs;
import com.kemall.marketing.coupon.domain.model.CouponTemplateScope;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 适用范围匹配器：计算「命中金额」（参与营销计算的明细行金额合计）。
 *
 * <p>匹配语义：存在任何 include 项时按 include 取并集，再剔除命中 exclude 的行；
 * 仅存在 exclude 项时取「未被排除」的行；include/exclude 均无则命中了 0。</p>
 */
@Component
public class ScopeMatcher {

    /** 活动范围命中金额。 */
    public long matchedAmount(List<ActivityScope> scopes, List<CalculationInputs.Item> items) {
        if (scopes == null || scopes.isEmpty() || items == null || items.isEmpty()) {
            return 0L;
        }
        List<ScopeRule> rules = new ArrayList<>(scopes.size());
        for (ActivityScope scope : scopes) {
            rules.add(new ScopeRule(scope.getScopeType().code(), scope.getTargetId(), scope.isInclude()));
        }
        return match(rules, items);
    }

    /** 优惠券范围命中金额。 */
    public long matchedAmountForCoupon(List<CouponTemplateScope> scopes, List<CalculationInputs.Item> items) {
        if (scopes == null || scopes.isEmpty() || items == null || items.isEmpty()) {
            return 0L;
        }
        List<ScopeRule> rules = new ArrayList<>(scopes.size());
        for (CouponTemplateScope scope : scopes) {
            boolean include = scope.getIncludeFlag() == com.kemall.marketing.activity.domain.model.IncludeFlag.INCLUDE;
            rules.add(new ScopeRule(scope.getScopeType().code(), scope.getTargetId(), include));
        }
        return match(rules, items);
    }

    /**
     * 判定单行是否命中范围（供分摊时筛选可分摊行）。
     */
    public boolean hits(List<ActivityScope> scopes, CalculationInputs.Item item) {
        if (scopes == null || scopes.isEmpty()) {
            return false;
        }
        return hitsByRules(toRules(scopes), item);
    }

    /**
     * 判定单行是否命中优惠券范围。
     */
    public boolean hitsForCoupon(List<CouponTemplateScope> scopes, CalculationInputs.Item item) {
        if (scopes == null || scopes.isEmpty()) {
            return false;
        }
        List<ScopeRule> rules = new ArrayList<>(scopes.size());
        for (CouponTemplateScope scope : scopes) {
            boolean include = scope.getIncludeFlag() == com.kemall.marketing.activity.domain.model.IncludeFlag.INCLUDE;
            rules.add(new ScopeRule(scope.getScopeType().code(), scope.getTargetId(), include));
        }
        return hitsByRules(rules, item);
    }

    private List<ScopeRule> toRules(List<ActivityScope> scopes) {
        List<ScopeRule> rules = new ArrayList<>(scopes.size());
        for (ActivityScope scope : scopes) {
            rules.add(new ScopeRule(scope.getScopeType().code(), scope.getTargetId(), scope.isInclude()));
        }
        return rules;
    }

    private long match(List<ScopeRule> rules, List<CalculationInputs.Item> items) {
        long sum = 0L;
        for (CalculationInputs.Item item : items) {
            if (hitsByRules(rules, item)) {
                sum += item.lineAmount();
            }
        }
        return sum;
    }

    private boolean hitsByRules(List<ScopeRule> rules, CalculationInputs.Item item) {
        boolean hasInclude = false;
        boolean included = false;
        boolean excluded = false;
        for (ScopeRule rule : rules) {
            boolean hit = hit(rule, item);
            if (rule.include()) {
                hasInclude = true;
                included = included || hit;
            } else {
                excluded = excluded || hit;
            }
        }
        if (excluded) {
            return false;
        }
        return hasInclude ? included : rules.stream().anyMatch(r -> !r.include());
    }

    private boolean hit(ScopeRule rule, CalculationInputs.Item item) {
        ScopeType type = ScopeType.fromCode(rule.scopeType());
        return switch (type) {
            case ALL_PRODUCTS -> true;
            case PRODUCT -> item.skuId() == rule.targetId();
            case CATEGORY -> item.categoryId() == rule.targetId();
            case BRAND -> item.brandId() == rule.targetId();
        };
    }

    private record ScopeRule(int scopeType, long targetId, boolean include) {
    }
}
