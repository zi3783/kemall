package com.kemall.marketing.usage.application.service;

import com.kemall.marketing.calculation.domain.repository.PromotionCalculationRepository;
import com.kemall.marketing.coupon.domain.model.CouponLogActionType;
import com.kemall.marketing.coupon.domain.model.CouponOperationType;
import com.kemall.marketing.coupon.domain.model.UserCoupon;
import com.kemall.marketing.coupon.domain.model.UserCouponStatus;
import com.kemall.marketing.coupon.domain.repository.UserCouponRepository;
import com.kemall.marketing.outbox.domain.model.MarketingEventTypes;
import com.kemall.marketing.usage.domain.model.PromotionUsage;
import com.kemall.marketing.usage.domain.repository.PromotionUsageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 权益生命周期事件应用服务：支付成功核销、订单取消释放。
 *
 * <p>两者均由 Kafka 事件驱动，按业务单号 + 状态机条件更新实现幂等。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BenefitEventAppService {

    private final PromotionCalculationRepository calculationRepository;
    private final PromotionUsageRepository usageRepository;
    private final UserCouponRepository userCouponRepository;
    private final CouponBenefitAuditor auditor;

    /**
     * 子订单支付成功核销。
     *
     * <p>usage 1→2；对应优惠券 1→2；当订单组内所有 usage 均已确认时，快照 1→2。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void confirmUsage(long tenantId, String orderNo, LocalDateTime paidAt) {
        List<PromotionUsage> usages = usageRepository.findByOrderNo(tenantId, orderNo);
        if (usages.isEmpty()) {
            log.info("[MARKETING][USAGE] 子订单无营销权益，跳过核销 orderNo={}", orderNo);
            return;
        }
        int affected = usageRepository.confirmByOrderNo(tenantId, orderNo, paidAt);
        if (affected == 0) {
            log.info("[MARKETING][USAGE] 权益已核销或已释放，幂等跳过 orderNo={}", orderNo);
            return;
        }
        for (PromotionUsage usage : usages) {
            if (!usage.getPromotionType().isCoupon()) {
                continue;
            }
            int used = userCouponRepository.markUsed(tenantId, usage.getPromotionId(), orderNo, paidAt);
            if (used > 0) {
                auditor.record(tenantId, usage.getPromotionId(), orderNo, orderNo, paidAt,
                        CouponOperationType.USE, CouponLogActionType.USE,
                        UserCouponStatus.LOCKED, UserCouponStatus.USED,
                        MarketingEventTypes.COUPON_USED, "订单支付成功核销优惠券");
            }
        }
        String orderGroupNo = usages.get(0).getOrderGroupNo();
        if (orderGroupNo != null && usageRepository.countNotConfirmedByOrderGroup(tenantId, orderGroupNo) == 0) {
            calculationRepository.confirmByOrderGroup(tenantId, orderGroupNo, paidAt);
        }
        log.info("[MARKETING][USAGE] 权益核销完成 orderNo={} rows={}", orderNo, affected);
    }

    /**
     * 订单组取消释放。
     */
    @Transactional(rollbackFor = Exception.class)
    public void releaseByOrderGroup(long tenantId, String orderGroupNo, String reason, LocalDateTime now) {
        doRelease(tenantId, orderGroupNo, reason, now);
    }

    /**
     * 子订单取消释放：先解析所属订单组，再整组释放。
     */
    @Transactional(rollbackFor = Exception.class)
    public void releaseByOrderNo(long tenantId, String orderNo, String reason, LocalDateTime now) {
        List<PromotionUsage> usages = usageRepository.findByOrderNo(tenantId, orderNo);
        if (usages.isEmpty()) {
            log.info("[MARKETING][USAGE] 子订单无营销权益，跳过释放 orderNo={}", orderNo);
            return;
        }
        String orderGroupNo = usages.get(0).getOrderGroupNo();
        if (orderGroupNo == null) {
            return;
        }
        doRelease(tenantId, orderGroupNo, reason, now);
    }

    private void doRelease(long tenantId, String orderGroupNo, String reason, LocalDateTime now) {
        List<UserCoupon> lockedCoupons = userCouponRepository.findLockedByOrderNo(tenantId, orderGroupNo);
        for (UserCoupon coupon : lockedCoupons) {
            int affected = userCouponRepository.unlock(tenantId, coupon.getId());
            if (affected > 0) {
                auditor.record(tenantId, coupon.getId(), orderGroupNo, "RELEASE:" + orderGroupNo, now,
                        CouponOperationType.UNLOCK, CouponLogActionType.UNLOCK,
                        UserCouponStatus.LOCKED, UserCouponStatus.UNUSED,
                        MarketingEventTypes.COUPON_RELEASED, reason);
            }
        }
        int released = usageRepository.releaseByOrderGroup(tenantId, orderGroupNo, now);
        calculationRepository.releaseByOrderGroup(tenantId, orderGroupNo);
        log.info("[MARKETING][USAGE] 权益释放完成 orderGroupNo={} coupons={} usages={}",
                orderGroupNo, lockedCoupons.size(), released);
    }
}
