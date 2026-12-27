package com.kemall.marketing.usage.job;

import com.kemall.marketing.coupon.domain.model.ExpiredLockRef;
import com.kemall.marketing.coupon.domain.repository.UserCouponRepository;
import com.kemall.marketing.usage.application.service.BenefitEventAppService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 优惠券锁定过期兜底任务。
 *
 * <p>处理「TCC Confirm 已锁定权益，但订单长时间未支付且取消事件丢失」产生的孤儿锁。
 * Redisson 锁做多实例互斥；按主键游标分批（每批 100 条），每条独立事务，
 * 单条失败不影响其他记录，下一轮调度自然重试。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CouponLockExpireJob {

    private static final String LOCK_KEY = "marketing:coupon:lock-expire:sweep";

    private static final int BATCH_SIZE = 100;

    private static final long LOCK_LEASE_SECONDS = 120L;

    private static final long FIXED_DELAY_MILLIS = 60_000L;

    private static final long INITIAL_DELAY_MILLIS = 45_000L;

    private final RedissonClient redissonClient;

    private final UserCouponRepository userCouponRepository;

    private final BenefitEventAppService benefitEventAppService;

    @Scheduled(fixedDelay = FIXED_DELAY_MILLIS, initialDelay = INITIAL_DELAY_MILLIS)
    public void sweep() {
        RLock lock = redissonClient.getLock(LOCK_KEY);
        boolean locked = false;
        try {
            locked = lock.tryLock(0, LOCK_LEASE_SECONDS, TimeUnit.SECONDS);
            if (!locked) {
                return;
            }
            doSweep();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("优惠券锁定过期扫描获取锁被中断", e);
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void doSweep() {
        long cursor = 0L;
        int releasedTotal = 0;
        while (true) {
            List<ExpiredLockRef> batch = userCouponRepository.scanExpiredLockCandidates(
                    cursor, LocalDateTime.now(), BATCH_SIZE);
            if (batch.isEmpty()) {
                break;
            }
            for (ExpiredLockRef ref : batch) {
                cursor = ref.couponId();
                try {
                    if (benefitEventAppService.releaseExpiredLock(ref.tenantId(), ref.couponId(),
                            ref.lockedOrderNo(), LocalDateTime.now())) {
                        releasedTotal++;
                    }
                } catch (Exception e) {
                    log.warn("优惠券锁定过期释放失败 tenantId={} couponId={} lockedOrderNo={}",
                            ref.tenantId(), ref.couponId(), ref.lockedOrderNo(), e);
                }
            }
            if (batch.size() < BATCH_SIZE) {
                break;
            }
        }
        if (releasedTotal > 0) {
            log.info("优惠券锁定过期扫描完成，本次释放 {} 张", releasedTotal);
        }
    }
}
