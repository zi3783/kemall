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
     * 订单组取消释放（整组取消：解锁全部锁定券并释放全部锁定 usage）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void releaseByOrderGroup(long tenantId, String orderGroupNo, String reason, LocalDateTime now) {
        doRelease(tenantId, orderGroupNo, reason, now);
    }

    /**
     * 子订单取消释放（精确到子订单）。
     *
     * <p>只释放该子订单的 usage；仅当该券在全部订单范围内已无有效 usage（锁定/已确认）时才解锁，
     * 避免订单组内单个子订单取消把其他子订单仍在使用的券释放掉。</p>
     */
    @Transactional(rollbackFor = Exception.class)
    public void releaseByOrderNo(long tenantId, String orderNo, String reason, LocalDateTime now) {
        List<PromotionUsage> usages = usageRepository.findByOrderNo(tenantId, orderNo);
        if (usages.isEmpty()) {
            log.info("[MARKETING][USAGE] 子订单无营销权益，跳过释放 orderNo={}", orderNo);
            return;
        }
        int released = usageRepository.releaseByOrderNo(tenantId, orderNo, now);
        if (released == 0) {
            log.info("[MARKETING][USAGE] 子订单权益已释放/已核销，幂等跳过 orderNo={}", orderNo);
            return;
        }
        List<Long> couponIds = usages.stream()
                .filter(usage -> usage.getPromotionType() != null && usage.getPromotionType().isCoupon())
                .map(PromotionUsage::getPromotionId)
                .distinct()
                .sorted()
                .toList();
        for (Long couponId : couponIds) {
            // 券仍被其他子订单使用（锁定或已确认）时不解锁
            if (usageRepository.countActiveByCoupon(tenantId, couponId) > 0) {
                continue;
            }
            int unlocked = userCouponRepository.unlock(tenantId, couponId);
            if (unlocked > 0) {
                auditor.record(tenantId, couponId, orderNo, "RELEASE:" + orderNo, now,
                        CouponOperationType.UNLOCK, CouponLogActionType.UNLOCK,
                        UserCouponStatus.LOCKED, UserCouponStatus.UNUSED,
                        MarketingEventTypes.COUPON_RELEASED, reason);
            }
        }
        String orderGroupNo = usages.get(0).getOrderGroupNo();
        convergeCalculationStatus(tenantId, orderGroupNo, now);
        log.info("[MARKETING][USAGE] 子订单权益释放完成 orderNo={} orderGroupNo={} usages={}",
                orderNo, orderGroupNo, released);
    }

    /**
     * 锁定超时兜底释放（定时任务调用，单条独立事务）。
     *
     * <p>处理「快照已锁定但订单长期未支付、取消事件又丢失」的孤儿锁：
     * 先按锁定订单组号释放残留锁定 usage，再无条件解锁该券。</p>
     *
     * @return true 本次完成释放；false 无需处理（已非锁定态 / 未到锁定过期时间 / 并发已处理）
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean releaseExpiredLock(long tenantId, long couponId, String lockedOrderNo, LocalDateTime now) {
        UserCoupon coupon = userCouponRepository.findByIdForUpdate(tenantId, couponId).orElse(null);
        if (coupon == null || coupon.getStatus() != UserCouponStatus.LOCKED) {
            return false;
        }
        if (coupon.getLockExpiredAt() == null || now.isBefore(coupon.getLockExpiredAt())) {
            return false;
        }
        if (lockedOrderNo != null && !lockedOrderNo.isBlank()) {
            usageRepository.releaseByOrderGroup(tenantId, lockedOrderNo, now);
            convergeCalculationStatus(tenantId, lockedOrderNo, now);
        }
        int unlocked = userCouponRepository.unlock(tenantId, couponId);
        if (unlocked == 0) {
            return false;
        }
        auditor.record(tenantId, couponId, lockedOrderNo, "LOCK-EXPIRE:" + couponId, now,
                CouponOperationType.UNLOCK, CouponLogActionType.UNLOCK,
                UserCouponStatus.LOCKED, UserCouponStatus.UNUSED,
                MarketingEventTypes.COUPON_RELEASED, "锁定超时未支付，系统自动释放");
        log.info("[MARKETING][USAGE] 锁定超时释放完成 tenantId={} couponId={} lockedOrderNo={}",
                tenantId, couponId, lockedOrderNo);
        return true;
    }

    /**
     * 快照状态收敛：组内全部确认 → 已确认；组内已无锁定记录（部分释放）→ 已失效；否则保持已锁定。
     */
    private void convergeCalculationStatus(long tenantId, String orderGroupNo, LocalDateTime now) {
        if (orderGroupNo == null) {
            return;
        }
        if (usageRepository.countNotConfirmedByOrderGroup(tenantId, orderGroupNo) == 0) {
            calculationRepository.confirmByOrderGroup(tenantId, orderGroupNo, now);
        } else if (usageRepository.countLockedByOrderGroup(tenantId, orderGroupNo) == 0) {
            calculationRepository.releaseByOrderGroup(tenantId, orderGroupNo);
        }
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
