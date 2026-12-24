package com.kemall.marketing.coupon.job;

import com.kemall.marketing.coupon.application.service.CouponExpireAppService;
import com.kemall.marketing.coupon.domain.model.ExpiredCouponRef;
import com.kemall.marketing.coupon.domain.repository.UserCouponRepository;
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
 * 用户优惠券过期扫描任务。
 *
 * <p>Redisson 锁做多实例互斥；按主键游标分批（每批 100 条），每条独立事务，
 * 单条失败不影响其他记录，下一轮调度自然重试。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CouponExpireJob {

    private static final String LOCK_KEY = "marketing:coupon:expire:sweep";

    private static final int BATCH_SIZE = 100;

    private static final long LOCK_LEASE_SECONDS = 120L;

    private static final long FIXED_DELAY_MILLIS = 60_000L;

    private static final long INITIAL_DELAY_MILLIS = 30_000L;

    private final RedissonClient redissonClient;
    private final UserCouponRepository userCouponRepository;
    private final CouponExpireAppService expireAppService;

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
            log.warn("优惠券过期扫描获取锁被中断", e);
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private void doSweep() {
        long cursor = 0L;
        int expiredTotal = 0;
        while (true) {
            List<ExpiredCouponRef> batch = userCouponRepository.scanExpiredCandidates(
                    cursor, LocalDateTime.now(), BATCH_SIZE);
            if (batch.isEmpty()) {
                break;
            }
            for (ExpiredCouponRef ref : batch) {
                cursor = ref.couponId();
                try {
                    if (expireAppService.expireOne(ref.tenantId(), ref.couponId())) {
                        expiredTotal++;
                    }
                } catch (Exception e) {
                    log.warn("优惠券过期处理失败 tenantId={} couponId={}", ref.tenantId(), ref.couponId(), e);
                }
            }
            if (batch.size() < BATCH_SIZE) {
                break;
            }
        }
        if (expiredTotal > 0) {
            log.info("优惠券过期扫描完成，本次处理 {} 张", expiredTotal);
        }
    }
}
