package com.kemall.marketing.usage.application.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.kemall.marketing.calculation.application.service.CalculationQueryAppService;
import com.kemall.marketing.calculation.domain.model.CalculationSnapshot;
import com.kemall.marketing.calculation.domain.model.CalculationStatus;
import com.kemall.marketing.calculation.domain.model.PromotionCalculation;
import com.kemall.marketing.calculation.domain.repository.PromotionCalculationRepository;
import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;
import com.kemall.marketing.coupon.domain.model.CouponLogActionType;
import com.kemall.marketing.coupon.domain.model.CouponOperationType;
import com.kemall.marketing.coupon.domain.model.UserCoupon;
import com.kemall.marketing.coupon.domain.model.UserCouponStatus;
import com.kemall.marketing.coupon.domain.repository.UserCouponRepository;
import com.kemall.marketing.outbox.domain.model.MarketingEventTypes;
import com.kemall.marketing.usage.domain.model.PromotionType;
import com.kemall.marketing.usage.domain.model.PromotionUsage;
import com.kemall.marketing.usage.domain.repository.PromotionUsageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 权益锁定 TCC 三阶段应用服务。
 *
 * <ul>
 *   <li><b>Try</b>：校验试算快照有效 → 按券 ID 升序锁定券（0→1）→ 快照 0→1；</li>
 *   <li><b>Confirm</b>：按快照预计算的 usages 批量落 promotion_usage(status=1)，快照保持已锁定；</li>
 *   <li><b>Cancel</b>：释放锁定券（1→0）、已落使用记录置释放、快照置失效。</li>
 * </ul>
 *
 * <p>空回滚 / 悬挂 / 二阶段重试幂等由 Seata fence 机制保证（tcc_fence_log）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BenefitTccAppService {

    /**
     * 锁定有效期（分钟）。
     *
     * <p>必须明显大于订单支付超时（trade `payment-timeout-minutes` 默认 30 分钟），
     * 否则锁定过期兜底任务可能在支付成功前后释放已成立订单的券。</p>
     */
    private static final long LOCK_TTL_MINUTES = 60L;

    private final PromotionCalculationRepository calculationRepository;
    private final PromotionUsageRepository usageRepository;
    private final UserCouponRepository userCouponRepository;
    private final CalculationQueryAppService calculationQueryAppService;
    private final CouponBenefitAuditor auditor;

    /**
     * Try：预占权益。
     *
     * @param bizId 全局事务 XID，用于操作记录幂等键
     * @return true 表示预占成功；false 表示快照无效（全局事务应回滚）
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean tryLock(long tenantId, String calculationNo, String orderGroupNo, String bizId) {
        LocalDateTime now = LocalDateTime.now();
        PromotionCalculation calculation = calculationRepository
                .findByCalculationNoForUpdate(tenantId, calculationNo).orElse(null);
        if (calculation == null) {
            log.warn("[MARKETING][TCC-TRY] 试算快照不存在 tenantId={} calculationNo={}", tenantId, calculationNo);
            return false;
        }
        if (calculation.getStatus() == CalculationStatus.RESERVED) {
            // Seata 重试 Try：同一订单组视为幂等成功
            return orderGroupNo == null || Objects.equals(orderGroupNo, calculation.getOrderGroupNo());
        }
        if (calculation.getStatus() != CalculationStatus.PREVIEW) {
            log.warn("[MARKETING][TCC-TRY] 快照状态不允许锁定 calculationNo={} status={}",
                    calculationNo, calculation.getStatus());
            return false;
        }
        if (calculation.isExpiredAt(now)) {
            log.warn("[MARKETING][TCC-TRY] 快照已过期 calculationNo={} expiredAt={}",
                    calculationNo, calculation.getExpiredAt());
            return false;
        }
        if (!Objects.equals(orderGroupNo, calculation.getOrderGroupNo())) {
            log.warn("[MARKETING][TCC-TRY] 订单组不一致 calculationNo={} expect={} actual={}",
                    calculationNo, calculation.getOrderGroupNo(), orderGroupNo);
            return false;
        }

        CalculationSnapshot.Snapshot snapshot = calculationQueryAppService.readSnapshot(calculation);
        List<Long> couponIds = snapshot.subOrders().stream()
                .flatMap(subOrder -> subOrder.usages().stream())
                .filter(usage -> usage.promotionType() == PromotionType.COUPON.code())
                .map(CalculationSnapshot.PlannedUsage::promotionId)
                .distinct()
                .sorted()
                .toList();

        LocalDateTime lockExpiredAt = now.plusMinutes(LOCK_TTL_MINUTES);
        for (Long couponId : couponIds) {
            int affected = userCouponRepository.lock(tenantId, couponId, orderGroupNo, now, lockExpiredAt);
            if (affected == 0) {
                throw new MarketingBusinessException(MarketingErrorCode.USER_COUPON_STATUS_INVALID,
                        Map.of("couponId", couponId, "reason", "优惠券不可锁定（已被使用或状态不符）"));
            }
            auditor.record(tenantId, couponId, orderGroupNo, bizId, now,
                    CouponOperationType.LOCK, CouponLogActionType.LOCK,
                    UserCouponStatus.UNUSED, UserCouponStatus.LOCKED,
                    MarketingEventTypes.COUPON_LOCKED, "订单锁定优惠券");
        }

        int updated = calculationRepository.updateStatus(tenantId, calculationNo,
                CalculationStatus.PREVIEW, CalculationStatus.RESERVED, null);
        if (updated == 0) {
            throw new MarketingBusinessException(MarketingErrorCode.CALCULATION_STATUS_INVALID,
                    Map.of("calculationNo", calculationNo));
        }
        log.info("[MARKETING][TCC-TRY] 权益预占成功 calculationNo={} orderGroupNo={} coupons={}",
                calculationNo, orderGroupNo, couponIds.size());
        return true;
    }

    /**
     * Confirm：把试算阶段预计算的 usages 落库为锁定记录。
     *
     * <p>Confirm 不再修改券状态（Try 已完成），保证二阶段不会因业务冲突失败。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean confirm(long tenantId, String calculationNo, String orderGroupNo) {
        PromotionCalculation calculation = calculationRepository
                .findByCalculationNoForUpdate(tenantId, calculationNo).orElse(null);
        if (calculation == null) {
            // Cancel 先到的悬挂场景由 fence 拦截；此处直接返回成功保证幂等
            log.warn("[MARKETING][TCC-CONFIRM] 快照不存在，跳过 calculationNo={}", calculationNo);
            return true;
        }
        if (usageRepository.existsByOrderGroup(tenantId, orderGroupNo)) {
            return true;
        }
        if (calculation.getStatus() != CalculationStatus.RESERVED) {
            log.warn("[MARKETING][TCC-CONFIRM] 快照未锁定，跳过 calculationNo={} status={}",
                    calculationNo, calculation.getStatus());
            return true;
        }

        CalculationSnapshot.Snapshot snapshot = calculationQueryAppService.readSnapshot(calculation);
        LocalDateTime now = LocalDateTime.now();
        List<PromotionUsage> usages = new ArrayList<>();
        for (CalculationSnapshot.SubOrder subOrder : snapshot.subOrders()) {
            for (CalculationSnapshot.PlannedUsage planned : subOrder.usages()) {
                usages.add(PromotionUsage.locked(IdWorker.getId(), tenantId, subOrder.shopId(),
                        planned.usageGroupNo(), subOrder.orderNo(), orderGroupNo,
                        PromotionType.fromCode(planned.promotionType()), planned.promotionId(),
                        planned.ruleVersion(), planned.discountAmount(), now));
            }
        }
        usages.sort((a, b) -> a.getOrderNo().compareTo(b.getOrderNo()));
        usageRepository.saveBatch(usages);
        log.info("[MARKETING][TCC-CONFIRM] 权益使用记录落库完成 orderGroupNo={} rows={}",
                orderGroupNo, usages.size());
        return true;
    }

    /**
     * Cancel：释放本次预占的全部权益。
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean cancel(long tenantId, String calculationNo, String orderGroupNo, String bizId) {
        LocalDateTime now = LocalDateTime.now();
        List<UserCoupon> lockedCoupons = userCouponRepository.findLockedByOrderNo(tenantId, orderGroupNo);
        for (UserCoupon coupon : lockedCoupons) {
            int affected = userCouponRepository.unlock(tenantId, coupon.getId());
            if (affected > 0) {
                auditor.record(tenantId, coupon.getId(), orderGroupNo, bizId, now,
                        CouponOperationType.UNLOCK, CouponLogActionType.UNLOCK,
                        UserCouponStatus.LOCKED, UserCouponStatus.UNUSED,
                        MarketingEventTypes.COUPON_RELEASED, "订单取消释放优惠券");
            }
        }
        usageRepository.releaseByOrderGroup(tenantId, orderGroupNo, now);
        calculationRepository.releaseByOrderGroup(tenantId, orderGroupNo);
        log.info("[MARKETING][TCC-CANCEL] 权益释放完成 orderGroupNo={} coupons={}",
                orderGroupNo, lockedCoupons.size());
        return true;
    }
}
