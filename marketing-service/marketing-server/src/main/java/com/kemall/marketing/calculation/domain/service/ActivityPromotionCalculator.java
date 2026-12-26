package com.kemall.marketing.calculation.domain.service;

import com.kemall.marketing.activity.domain.model.Activity;
import com.kemall.marketing.activity.domain.model.ActivityRule;
import com.kemall.marketing.activity.domain.model.ActivityScope;
import com.kemall.marketing.activity.domain.model.RuleType;
import com.kemall.marketing.calculation.domain.model.ActivityCatalog;
import com.kemall.marketing.calculation.domain.model.CalculationInputs;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 活动优惠计算器。
 *
 * <p>每个子订单只应用一个活动。择优顺序：店铺活动优先于租户级活动 → 规则 priority 升序 →
 * 优惠金额降序。活动优惠仅在命中范围的明细行间按金额比例分摊，尾差并入最后一行。</p>
 */
@Component
@RequiredArgsConstructor
public class ActivityPromotionCalculator {

    private final ScopeMatcher scopeMatcher;
    private final DiscountAllocator discountAllocator;

    /**
     * 单个子订单的活动应用结果。
     */
    public record ActivityApplication(long activityId, String activityNo, long ruleId, int ruleVersion,
                                      int ruleType, long thresholdAmount, boolean stackable,
                                      long discountAmount, Map<Long, Long> lineDiscounts) {
    }

    private record Best(Activity activity, ActivityRule rule, long discountAmount) {
    }

    /**
     * 为子订单选择最优活动并完成行级分摊。
     */
    public Optional<ActivityApplication> apply(ActivityCatalog catalog, long shopId,
                                               List<CalculationInputs.Item> items) {
        if (catalog == null || catalog.isEmpty() || items == null || items.isEmpty()) {
            return Optional.empty();
        }
        Best best = null;
        for (ActivityCatalog.Candidate candidate : catalog.candidatesFor(shopId)) {
            Activity activity = candidate.activity();
            for (ActivityRule rule : candidate.rules()) {
                List<ActivityScope> scopes = candidate.scopesOf(rule.getId());
                long matched = scopeMatcher.matchedAmount(scopes, items);
                long discount = computeDiscount(rule, matched);
                if (discount <= 0) {
                    continue;
                }
                if (better(activity, rule, discount, best)) {
                    best = new Best(activity, rule, discount);
                }
            }
        }
        if (best == null) {
            return Optional.empty();
        }
        final Best selected = best;

        List<ActivityScope> bestScopes = catalog.candidatesFor(shopId).stream()
                .filter(c -> c.activity().getId().equals(selected.activity().getId()))
                .findFirst()
                .map(c -> c.scopesOf(selected.rule().getId()))
                .orElse(List.of());

        List<Long> lineNos = new ArrayList<>();
        List<Long> weights = new ArrayList<>();
        for (CalculationInputs.Item item : items) {
            if (scopeMatcher.hits(bestScopes, item)) {
                lineNos.add(item.lineNo());
                weights.add(item.lineAmount());
            }
        }
        Map<Long, Long> lineDiscounts = discountAllocator.allocate(best.discountAmount(), lineNos, weights);

        return Optional.of(new ActivityApplication(best.activity().getId(), best.activity().getActivityNo(),
                best.rule().getId(), best.rule().getRuleVersion(), best.rule().getRuleType().code(),
                best.rule().getThresholdAmount(), best.activity().isStackable(),
                best.discountAmount(), lineDiscounts));
    }

    /**
     * 计算活动优惠金额（不超过命中金额）。
     */
    private long computeDiscount(ActivityRule rule, long matched) {
        if (matched <= 0 || matched < rule.getThresholdAmount()) {
            return 0L;
        }
        if (rule.getRuleType() == RuleType.THRESHOLD_REDUCTION) {
            return Math.min(rule.getDiscountAmount(), matched);
        }
        long discount = matched * rule.getDiscountRate() / 10_000L;
        if (rule.getMaxDiscountAmount() > 0) {
            discount = Math.min(discount, rule.getMaxDiscountAmount());
        }
        return Math.min(discount, matched);
    }

    private boolean better(Activity activity, ActivityRule rule, long discount, Best current) {
        if (current == null) {
            return true;
        }
        int scopeRank = activity.getShopId() == 0L ? 1 : 0;
        int currentRank = current.activity().getShopId() == 0L ? 1 : 0;
        if (scopeRank != currentRank) {
            return scopeRank < currentRank;
        }
        if (rule.getPriority() != current.rule().getPriority()) {
            return rule.getPriority() < current.rule().getPriority();
        }
        return discount > current.discountAmount();
    }
}
