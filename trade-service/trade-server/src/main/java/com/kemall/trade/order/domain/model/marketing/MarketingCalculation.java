package com.kemall.trade.order.domain.model.marketing;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 营销试算结果（domain 层模型，来自结算试算与下单查询）。
 *
 * <p>状态字典：0 试算 1 已锁定 2 已确认 3 已失效；下单只接受 {@code PREVIEW} 且未过期的结果。</p>
 */
public record MarketingCalculation(String calculationNo, String orderGroupNo, int status,
                                   long originalAmount, long promotionDiscount, long couponDiscount,
                                   long totalDiscount, long payableAmount, LocalDateTime expiredAt,
                                   List<SubOrder> subOrders) {

    /** 试算状态：可被下单消费 */
    public static final int STATUS_PREVIEW = 0;

    public boolean isPreview() {
        return status == STATUS_PREVIEW;
    }

    public boolean isExpired(LocalDateTime now) {
        return expiredAt == null || now.isAfter(expiredAt);
    }

    public record SubOrder(String orderNo, long shopId, long originalAmount, long activityDiscount,
                           long couponDiscount, List<Line> lines, List<Usage> usages) {

        public long totalDiscount() {
            return activityDiscount + couponDiscount;
        }

        public long payableAmount() {
            return originalAmount - totalDiscount();
        }
    }

    public record Line(long lineNo, long skuId, long originalAmount,
                       long activityDiscount, long couponDiscount) {

        public long totalDiscount() {
            return activityDiscount + couponDiscount;
        }
    }

    public record Usage(int promotionType, long promotionId, Integer ruleVersion, long discountAmount) {

        /** 优惠类型：1 营销活动 */
        public static final int TYPE_ACTIVITY = 1;

        /** 优惠类型：2 优惠券 */
        public static final int TYPE_COUPON = 2;
    }
}
