package com.kemall.marketing.calculation.domain.model;

import java.util.List;

/**
 * 营销计算快照结构（落库到 promotion_calculation.calculation_snapshot）。
 *
 * <p>{@code usages} 为预计算块：锁定阶段直接读取生成 promotion_usage，不重新计算，
 * 保证试算与实际下单金额严格一致。</p>
 */
public final class CalculationSnapshot {

    private CalculationSnapshot() {
    }

    public record AppliedActivity(long activityId, String activityNo, long ruleId, int ruleVersion,
                                  int ruleType, long thresholdAmount, long discountAmount) {
    }

    public record AppliedCoupon(long couponId, String couponCode, long templateId, int couponType,
                                long thresholdAmount, long discountAmount) {
    }

    /**
     * 一条待落库的权益使用计划，对应一行 promotion_usage。
     */
    public record PlannedUsage(int promotionType, long promotionId, Integer ruleVersion,
                               String usageGroupNo, long discountAmount) {
    }

    public record Line(long lineNo, long skuId, long originalAmount, long activityDiscount, long couponDiscount) {
    }

    public record SubOrder(String orderNo, long shopId, long originalAmount, long activityDiscount,
                           long couponDiscount, List<Line> lines, List<PlannedUsage> usages) {
    }

    public record Totals(long originalAmount, long promotionDiscount, long couponDiscount,
                         long totalDiscount, long payableAmount) {
    }

    public record Snapshot(CalculationInputs.OrderGroup input, AppliedActivity activity,
                           AppliedCoupon coupon, boolean stacked,
                           List<SubOrder> subOrders, Totals totals) {
    }
}
