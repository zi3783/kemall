package com.kemall.marketing.calculation.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.marketing.activity.domain.model.Activity;
import com.kemall.marketing.activity.domain.model.ActivityRule;
import com.kemall.marketing.activity.domain.model.ActivityScope;
import com.kemall.marketing.activity.domain.repository.ActivityRepository;
import com.kemall.marketing.activity.domain.repository.ActivityRuleRepository;
import com.kemall.marketing.activity.domain.repository.ActivityScopeRepository;
import com.kemall.marketing.calculation.application.command.CalculationCommand;
import com.kemall.marketing.calculation.application.dto.CalculationResp;
import com.kemall.marketing.calculation.domain.model.ActivityCatalog;
import com.kemall.marketing.calculation.domain.model.CalculationInputs;
import com.kemall.marketing.calculation.domain.model.CalculationSnapshot;
import com.kemall.marketing.calculation.domain.model.CalculationStatus;
import com.kemall.marketing.calculation.domain.model.CouponContext;
import com.kemall.marketing.calculation.domain.model.PromotionCalculation;
import com.kemall.marketing.calculation.domain.repository.PromotionCalculationRepository;
import com.kemall.marketing.calculation.domain.service.ActivityPromotionCalculator;
import com.kemall.marketing.calculation.domain.service.CouponPromotionCalculator;
import com.kemall.marketing.calculation.domain.service.StackingResolver;
import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;
import com.kemall.marketing.coupon.domain.model.CouponTemplate;
import com.kemall.marketing.coupon.domain.model.CouponTemplateScope;
import com.kemall.marketing.coupon.domain.model.UserCoupon;
import com.kemall.marketing.coupon.domain.repository.CouponTemplateRepository;
import com.kemall.marketing.coupon.domain.repository.CouponTemplateScopeRepository;
import com.kemall.marketing.coupon.domain.repository.UserCouponRepository;
import com.kemall.marketing.usage.domain.model.PromotionType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 营销试算应用服务。
 *
 * <p>试算仅生成计算快照，不锁定优惠券、不占用活动名额。活动/规则/范围与券模板/范围
 * 全部批量预加载，整个订单组固定 6~8 条 SQL 完成。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CalculationAppService {

    private static final int MAX_SUB_ORDERS = 20;

    private static final int MAX_ITEMS_PER_SUB_ORDER = 200;

    /** 试算结果有效期（分钟） */
    private static final long TRIAL_TTL_MINUTES = 10L;

    private static final String CALCULATION_NO_PREFIX = "MC";

    private static final String USAGE_GROUP_PREFIX = "UG";

    private final ActivityRepository activityRepository;
    private final ActivityRuleRepository activityRuleRepository;
    private final ActivityScopeRepository activityScopeRepository;
    private final UserCouponRepository userCouponRepository;
    private final CouponTemplateRepository couponTemplateRepository;
    private final CouponTemplateScopeRepository couponTemplateScopeRepository;
    private final PromotionCalculationRepository calculationRepository;

    private final ActivityPromotionCalculator activityPromotionCalculator;
    private final CouponPromotionCalculator couponPromotionCalculator;
    private final StackingResolver stackingResolver;
    private final ObjectMapper objectMapper;

    /**
     * 执行试算并落库快照。
     */
    @Transactional(rollbackFor = Exception.class)
    public CalculationResp calculate(CalculationCommand cmd, long tenantId, long userId) {
        LocalDateTime now = LocalDateTime.now();
        List<CalculationInputs.SubOrder> subOrders = normalize(cmd);

        // 1. 活动预加载
        ActivityCatalog catalog = loadCatalog(tenantId, subOrders, now);

        // 2. 逐子订单计算活动优惠
        Map<String, ActivityPromotionCalculator.ActivityApplication> activityByOrder = new LinkedHashMap<>();
        long totalActivityDiscount = 0L;
        boolean activityStackable = true;
        for (CalculationInputs.SubOrder subOrder : subOrders) {
            Optional<ActivityPromotionCalculator.ActivityApplication> application =
                    activityPromotionCalculator.apply(catalog, subOrder.shopId(), subOrder.items());
            if (application.isPresent()) {
                ActivityPromotionCalculator.ActivityApplication app = application.get();
                activityByOrder.put(subOrder.orderNo(), app);
                totalActivityDiscount += app.discountAmount();
                activityStackable = activityStackable && app.stackable();
            }
        }

        // 3. 优惠券计算
        CouponContext couponContext = loadCoupon(tenantId, userId, cmd.getCouponCode());
        CouponPromotionCalculator.CouponApplication couponApplication = couponContext == null
                ? null
                : couponPromotionCalculator.apply(couponContext, subOrders, now);
        long totalCouponDiscount = couponApplication == null ? 0L : couponApplication.discountAmount();
        boolean couponStackable = couponApplication != null && couponApplication.stackable();

        // 4. 叠加裁决
        StackingResolver.Decision decision = stackingResolver.resolve(
                totalActivityDiscount, totalCouponDiscount, activityStackable, couponStackable);

        // 5. 构建快照
        String couponUsageGroupNo = decision.keepCoupon() ? USAGE_GROUP_PREFIX + IdWorker.getId() : null;
        List<CalculationSnapshot.SubOrder> snapshotSubOrders = new ArrayList<>(subOrders.size());
        long originalTotal = 0L;
        long promotionTotal = 0L;
        long couponTotal = 0L;

        for (CalculationInputs.SubOrder subOrder : subOrders) {
            ActivityPromotionCalculator.ActivityApplication activityApp = activityByOrder.get(subOrder.orderNo());
            CouponPromotionCalculator.SubOrderShare couponShare = decision.keepCoupon() && couponApplication != null
                    ? couponApplication.shares().get(subOrder.orderNo())
                    : null;

            long subOriginal = 0L;
            long subActivity = 0L;
            long subCoupon = 0L;
            List<CalculationSnapshot.Line> lines = new ArrayList<>(subOrder.items().size());
            for (CalculationInputs.Item item : subOrder.items()) {
                long lineActivity = decision.keepActivity() && activityApp != null
                        ? activityApp.lineDiscounts().getOrDefault(item.lineNo(), 0L)
                        : 0L;
                long lineCoupon = couponShare == null
                        ? 0L
                        : couponShare.lineDiscounts().getOrDefault(item.lineNo(), 0L);
                subOriginal += item.lineAmount();
                subActivity += lineActivity;
                subCoupon += lineCoupon;
                lines.add(new CalculationSnapshot.Line(item.lineNo(), item.skuId(), item.lineAmount(),
                        lineActivity, lineCoupon));
            }

            List<CalculationSnapshot.PlannedUsage> usages = new ArrayList<>();
            if (subActivity > 0 && activityApp != null) {
                usages.add(new CalculationSnapshot.PlannedUsage(PromotionType.ACTIVITY.code(),
                        activityApp.activityId(), activityApp.ruleVersion(),
                        USAGE_GROUP_PREFIX + IdWorker.getId(), subActivity));
            }
            if (subCoupon > 0) {
                usages.add(new CalculationSnapshot.PlannedUsage(PromotionType.COUPON.code(),
                        couponApplication.couponId(), null, couponUsageGroupNo, subCoupon));
            }

            originalTotal += subOriginal;
            promotionTotal += subActivity;
            couponTotal += subCoupon;
            snapshotSubOrders.add(new CalculationSnapshot.SubOrder(subOrder.orderNo(), subOrder.shopId(),
                    subOriginal, subActivity, subCoupon, lines, usages));
        }

        long totalDiscount = promotionTotal + couponTotal;
        if (totalDiscount > originalTotal) {
            throw new MarketingBusinessException(MarketingErrorCode.CALCULATION_AMOUNT_INVALID,
                    Map.of("originalAmount", originalTotal, "totalDiscount", totalDiscount));
        }
        long payableAmount = originalTotal - totalDiscount;

        CalculationSnapshot.AppliedActivity appliedActivity = decision.keepActivity()
                ? toAppliedActivity(activityByOrder, promotionTotal) : null;
        CalculationSnapshot.AppliedCoupon appliedCoupon = decision.keepCoupon()
                ? new CalculationSnapshot.AppliedCoupon(couponApplication.couponId(),
                couponApplication.couponCode(), couponApplication.templateId(),
                couponApplication.couponType(), couponApplication.thresholdAmount(), couponTotal)
                : null;

        CalculationInputs.OrderGroup input = new CalculationInputs.OrderGroup(
                cmd.getOrderGroupNo(), userId, subOrders,
                cmd.getCouponCode() == null ? List.of() : List.of(cmd.getCouponCode()));
        CalculationSnapshot.Snapshot snapshot = new CalculationSnapshot.Snapshot(
                input, appliedActivity, appliedCoupon, decision.stacked(), snapshotSubOrders,
                new CalculationSnapshot.Totals(originalTotal, promotionTotal, couponTotal,
                        totalDiscount, payableAmount));

        long calculationId = IdWorker.getId();
        PromotionCalculation calculation = PromotionCalculation.builder()
                .id(calculationId)
                .tenantId(tenantId)
                .orderGroupNo(cmd.getOrderGroupNo())
                .calculationNo(CALCULATION_NO_PREFIX + calculationId)
                .status(CalculationStatus.PREVIEW)
                .originalAmount(originalTotal)
                .promotionDiscount(promotionTotal)
                .couponDiscount(couponTotal)
                .totalDiscount(totalDiscount)
                .payableAmount(payableAmount)
                .calculationSnapshot(writeSnapshot(snapshot))
                .expiredAt(now.plusMinutes(TRIAL_TTL_MINUTES))
                .build();
        calculationRepository.save(calculation);

        return toResp(calculation, snapshot);
    }

    private CalculationSnapshot.AppliedActivity toAppliedActivity(
            Map<String, ActivityPromotionCalculator.ActivityApplication> activityByOrder, long promotionTotal) {
        ActivityPromotionCalculator.ActivityApplication first = activityByOrder.values().iterator().next();
        return new CalculationSnapshot.AppliedActivity(first.activityId(), first.activityNo(), first.ruleId(),
                first.ruleVersion(), first.ruleType(), first.thresholdAmount(), promotionTotal);
    }

    private ActivityCatalog loadCatalog(long tenantId, List<CalculationInputs.SubOrder> subOrders,
                                        LocalDateTime now) {
        List<Long> shopIds = new ArrayList<>();
        shopIds.add(0L);
        for (CalculationInputs.SubOrder subOrder : subOrders) {
            if (!shopIds.contains(subOrder.shopId())) {
                shopIds.add(subOrder.shopId());
            }
        }
        List<Activity> activities = activityRepository.findActiveCandidates(tenantId, shopIds, now);
        if (activities.isEmpty()) {
            return ActivityCatalog.empty();
        }
        List<Long> activityIds = activities.stream().map(Activity::getId).distinct().toList();
        List<Integer> versions = activities.stream().map(Activity::getRuleVersion).distinct().toList();
        List<ActivityRule> rules = activityRuleRepository.findByActivityIds(tenantId, activityIds, versions);
        List<ActivityScope> scopes = activityScopeRepository.findByActivityIds(tenantId, activityIds, versions);
        return ActivityCatalog.of(activities, rules, scopes);
    }

    private CouponContext loadCoupon(long tenantId, long userId, String couponCode) {
        if (couponCode == null || couponCode.isBlank()) {
            return null;
        }
        UserCoupon coupon = userCouponRepository.findByCouponCode(tenantId, userId, couponCode)
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.USER_COUPON_NOT_FOUND,
                        Map.of("couponCode", couponCode)));
        CouponTemplate template = couponTemplateRepository.findById(tenantId, coupon.getTemplateId())
                .orElseThrow(() -> new MarketingBusinessException(MarketingErrorCode.COUPON_TEMPLATE_NOT_FOUND,
                        Map.of("couponCode", couponCode)));
        List<CouponTemplateScope> scopes = couponTemplateScopeRepository.findByTemplateIds(
                tenantId, List.of(template.getId()));
        return new CouponContext(coupon, template, scopes);
    }

    private List<CalculationInputs.SubOrder> normalize(CalculationCommand cmd) {
        if (cmd.getSubOrders() == null || cmd.getSubOrders().isEmpty()) {
            throw new MarketingBusinessException(MarketingErrorCode.CALCULATION_INPUT_INVALID,
                    Map.of("reason", "子订单不能为空"));
        }
        if (cmd.getSubOrders().size() > MAX_SUB_ORDERS) {
            throw new MarketingBusinessException(MarketingErrorCode.CALCULATION_INPUT_INVALID,
                    Map.of("reason", "子订单数量超限", "max", MAX_SUB_ORDERS,
                            "actual", cmd.getSubOrders().size()));
        }
        List<CalculationInputs.SubOrder> result = new ArrayList<>(cmd.getSubOrders().size());
        for (CalculationCommand.SubOrderCommand subOrder : cmd.getSubOrders()) {
            if (subOrder.getItems() == null || subOrder.getItems().isEmpty()) {
                throw new MarketingBusinessException(MarketingErrorCode.CALCULATION_INPUT_INVALID,
                        Map.of("reason", "明细行不能为空", "orderNo", subOrder.getOrderNo()));
            }
            if (subOrder.getItems().size() > MAX_ITEMS_PER_SUB_ORDER) {
                throw new MarketingBusinessException(MarketingErrorCode.CALCULATION_INPUT_INVALID,
                        Map.of("reason", "明细行数量超限", "orderNo", subOrder.getOrderNo(),
                                "max", MAX_ITEMS_PER_SUB_ORDER, "actual", subOrder.getItems().size()));
            }
            List<CalculationInputs.Item> items = new ArrayList<>(subOrder.getItems().size());
            for (CalculationCommand.ItemCommand item : subOrder.getItems()) {
                if (item.getLineNo() == null || item.getSkuId() == null
                        || item.getQuantity() <= 0 || item.getLineAmount() < 0) {
                    throw new MarketingBusinessException(MarketingErrorCode.CALCULATION_INPUT_INVALID,
                            Map.of("reason", "明细行号/商品/数量/金额不合法", "orderNo", subOrder.getOrderNo()));
                }
                items.add(new CalculationInputs.Item(item.getLineNo(), item.getSkuId(), item.getCategoryId(),
                        item.getBrandId(), item.getQuantity(), item.getUnitPrice(), item.getLineAmount()));
            }
            result.add(new CalculationInputs.SubOrder(subOrder.getOrderNo(),
                    subOrder.getShopId() == null ? 0L : subOrder.getShopId(), items));
        }
        return result;
    }

    private String writeSnapshot(CalculationSnapshot.Snapshot snapshot) {
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            throw new MarketingBusinessException(MarketingErrorCode.CALCULATION_SNAPSHOT_INVALID,
                    Map.of("orderGroupNo", snapshot.input().orderGroupNo()), e);
        }
    }

    /**
     * 快照对象 → 响应。
     */
    public static CalculationResp toResp(PromotionCalculation calculation, CalculationSnapshot.Snapshot snapshot) {
        CalculationResp resp = new CalculationResp();
        resp.setCalculationNo(calculation.getCalculationNo());
        resp.setOrderGroupNo(calculation.getOrderGroupNo());
        resp.setStatus(calculation.getStatus() == null ? null : calculation.getStatus().code());
        resp.setOriginalAmount(calculation.getOriginalAmount());
        resp.setPromotionDiscount(calculation.getPromotionDiscount());
        resp.setCouponDiscount(calculation.getCouponDiscount());
        resp.setTotalDiscount(calculation.getTotalDiscount());
        resp.setPayableAmount(calculation.getPayableAmount());
        resp.setExpiredAt(calculation.getExpiredAt());

        List<CalculationResp.SubOrderResp> subOrderResps = new ArrayList<>();
        for (CalculationSnapshot.SubOrder subOrder : snapshot.subOrders()) {
            CalculationResp.SubOrderResp subResp = new CalculationResp.SubOrderResp();
            subResp.setOrderNo(subOrder.orderNo());
            subResp.setShopId(subOrder.shopId());
            subResp.setOriginalAmount(subOrder.originalAmount());
            subResp.setActivityDiscount(subOrder.activityDiscount());
            subResp.setCouponDiscount(subOrder.couponDiscount());

            List<CalculationResp.LineResp> lineResps = new ArrayList<>();
            for (CalculationSnapshot.Line line : subOrder.lines()) {
                CalculationResp.LineResp lineResp = new CalculationResp.LineResp();
                lineResp.setLineNo(line.lineNo());
                lineResp.setSkuId(line.skuId());
                lineResp.setOriginalAmount(line.originalAmount());
                lineResp.setActivityDiscount(line.activityDiscount());
                lineResp.setCouponDiscount(line.couponDiscount());
                lineResps.add(lineResp);
            }
            subResp.setLines(lineResps);

            List<CalculationResp.UsageResp> usageResps = new ArrayList<>();
            for (CalculationSnapshot.PlannedUsage usage : subOrder.usages()) {
                CalculationResp.UsageResp usageResp = new CalculationResp.UsageResp();
                usageResp.setPromotionType(usage.promotionType());
                usageResp.setPromotionId(usage.promotionId());
                usageResp.setRuleVersion(usage.ruleVersion());
                usageResp.setUsageGroupNo(usage.usageGroupNo());
                usageResp.setDiscountAmount(usage.discountAmount());
                usageResps.add(usageResp);
            }
            subResp.setUsages(usageResps);
            subOrderResps.add(subResp);
        }
        resp.setSubOrders(subOrderResps);
        return resp;
    }
}
