package com.kemall.marketing.calculation.domain.service;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;
import com.kemall.marketing.calculation.domain.model.CalculationInputs;
import com.kemall.marketing.calculation.domain.model.CouponContext;
import com.kemall.marketing.coupon.domain.model.CouponTemplate;
import com.kemall.marketing.coupon.domain.model.CouponTemplateStatus;
import com.kemall.marketing.coupon.domain.model.CouponType;
import com.kemall.marketing.coupon.domain.model.UserCoupon;
import com.kemall.marketing.coupon.domain.model.UserCouponStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 优惠券优惠计算器。
 *
 * <p>券以「订单组」为粒度计算一次总优惠，再按各子订单命中金额比例分摊到子订单、明细行，
 * 尾差并入最后一个元素。平台/租户券（shop_id=0）可跨店铺使用，店铺券仅适用于对应店铺子订单。</p>
 */
@Component
@RequiredArgsConstructor
public class CouponPromotionCalculator {

    private final ScopeMatcher scopeMatcher;
    private final DiscountAllocator discountAllocator;

    /**
     * 子订单维度的券分摊结果。
     */
    public record SubOrderShare(String orderNo, long matchedAmount, long discountAmount,
                                Map<Long, Long> lineDiscounts) {
    }

    /**
     * 券应用结果。
     */
    public record CouponApplication(long couponId, String couponCode, long templateId, int couponType,
                                    long thresholdAmount, boolean stackable, long discountAmount,
                                    Map<String, SubOrderShare> shares) {
    }

    /**
     * 校验并计算优惠券优惠，返回按子订单分摊的结果。
     */
    public CouponApplication apply(CouponContext context, List<CalculationInputs.SubOrder> subOrders,
                                   LocalDateTime now) {
        if (context == null) {
            throw new MarketingBusinessException(MarketingErrorCode.USER_COUPON_NOT_FOUND);
        }
        UserCoupon coupon = context.coupon();
        CouponTemplate template = context.template();
        if (coupon == null) {
            throw new MarketingBusinessException(MarketingErrorCode.USER_COUPON_NOT_FOUND);
        }
        if (coupon.getStatus() != UserCouponStatus.UNUSED) {
            throw new MarketingBusinessException(MarketingErrorCode.USER_COUPON_STATUS_INVALID,
                    Map.of("couponCode", coupon.getCouponCode(), "currentStatus", coupon.getStatus().name()));
        }
        if (now.isBefore(coupon.getValidStartAt()) || now.isAfter(coupon.getValidEndAt())) {
            throw new MarketingBusinessException(MarketingErrorCode.USER_COUPON_EXPIRED,
                    Map.of("couponCode", coupon.getCouponCode(),
                            "validStartAt", coupon.getValidStartAt(),
                            "validEndAt", coupon.getValidEndAt()));
        }
        if (template == null) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_NOT_FOUND,
                    Map.of("couponCode", coupon.getCouponCode()));
        }
        if (template.getStatus() != CouponTemplateStatus.ACTIVE) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_STATUS_INVALID,
                    Map.of("templateNo", template.getTemplateNo(), "currentStatus", template.getStatus().name()));
        }

        // 店铺适用范围：店铺券只作用于归属店铺，平台/租户券跨店铺
        long couponShopId = coupon.getShopId() == null ? 0L : coupon.getShopId();
        List<CalculationInputs.SubOrder> applicable = new ArrayList<>();
        for (CalculationInputs.SubOrder subOrder : subOrders) {
            if (couponShopId == 0L || couponShopId == subOrder.shopId()) {
                applicable.add(subOrder);
            }
        }
        if (applicable.isEmpty()) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_SCOPE_INVALID,
                    Map.of("couponCode", coupon.getCouponCode(),
                            "reason", "优惠券归属店铺与订单店铺不匹配"));
        }

        // 各子订单命中金额
        Map<String, Long> matchedByOrder = new LinkedHashMap<>();
        Map<String, List<CalculationInputs.Item>> eligibleItemsByOrder = new LinkedHashMap<>();
        long totalMatched = 0L;
        for (CalculationInputs.SubOrder subOrder : applicable) {
            List<CalculationInputs.Item> eligible = new ArrayList<>();
            long matched = 0L;
            for (CalculationInputs.Item item : subOrder.items()) {
                if (scopeMatcher.hitsForCoupon(context.scopes(), item)) {
                    eligible.add(item);
                    matched += item.lineAmount();
                }
            }
            if (matched > 0) {
                matchedByOrder.put(subOrder.orderNo(), matched);
                eligibleItemsByOrder.put(subOrder.orderNo(), eligible);
                totalMatched += matched;
            }
        }
        if (totalMatched <= 0) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_SCOPE_INVALID,
                    Map.of("couponCode", coupon.getCouponCode(), "reason", "订单商品不在优惠券适用范围内"));
        }
        if (totalMatched < template.getThresholdAmount()) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_SCOPE_INVALID,
                    Map.of("couponCode", coupon.getCouponCode(),
                            "reason", "未满足优惠券使用门槛",
                            "thresholdAmount", template.getThresholdAmount(),
                            "matchedAmount", totalMatched));
        }

        long discount = computeDiscount(template, totalMatched);
        if (discount <= 0) {
            throw new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_SCOPE_INVALID,
                    Map.of("couponCode", coupon.getCouponCode(), "reason", "优惠券优惠金额为0"));
        }

        // 子订单间分摊
        List<String> orderNos = new ArrayList<>(matchedByOrder.keySet());
        long allocated = 0L;
        Map<String, SubOrderShare> shares = new LinkedHashMap<>();
        for (int i = 0; i < orderNos.size(); i++) {
            String orderNo = orderNos.get(i);
            long orderMatched = matchedByOrder.get(orderNo);
            long orderShare;
            if (i == orderNos.size() - 1) {
                orderShare = discount - allocated;
            } else {
                orderShare = discount * orderMatched / totalMatched;
            }
            allocated += orderShare;

            List<Long> lineNos = new ArrayList<>();
            List<Long> weights = new ArrayList<>();
            for (CalculationInputs.Item item : eligibleItemsByOrder.get(orderNo)) {
                lineNos.add(item.lineNo());
                weights.add(item.lineAmount());
            }
            Map<Long, Long> lineDiscounts = discountAllocator.allocate(orderShare, lineNos, weights);
            shares.put(orderNo, new SubOrderShare(orderNo, orderMatched, orderShare, lineDiscounts));
        }

        return new CouponApplication(coupon.getId(), coupon.getCouponCode(), template.getId(),
                template.getCouponType().code(), template.getThresholdAmount(), template.isStackable(),
                discount, shares);
    }

    private long computeDiscount(CouponTemplate template, long matched) {
        CouponType type = template.getCouponType();
        long discount;
        if (type == CouponType.FIXED) {
            discount = template.getDiscountAmount();
        } else if (type == CouponType.THRESHOLD) {
            discount = template.getDiscountAmount();
        } else {
            discount = matched * template.getDiscountRate() / 10_000L;
            if (template.getMaxDiscountAmount() > 0) {
                discount = Math.min(discount, template.getMaxDiscountAmount());
            }
        }
        return Math.min(discount, matched);
    }
}
