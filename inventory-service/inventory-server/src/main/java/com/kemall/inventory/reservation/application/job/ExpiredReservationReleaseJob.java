package com.kemall.inventory.reservation.application.job;

import com.kemall.inventory.reservation.domain.model.StockReservation;
import com.kemall.inventory.reservation.domain.repository.ReservationRepository;
import com.kemall.inventory.reservation.application.service.ReservationCommandAppService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 过期预占释放定时任务。
 *
 * <p>每分钟扫描 status=1 且 expire_at < now 的预占记录，逐条调用
 * {@link ReservationCommandAppService#expire} 释放预占库存。</p>
 *
 * <p>并发控制：使用 Redisson 分布式锁 {@code inv:job:expire-reservation}
 * 保证多实例下只有一个实例执行；锁租期 2 分钟覆盖单轮执行时长。</p>
 *
 * <p>幂等：每条预占使用固定幂等键 {@code EXPIRE-{reservationNo}}，
 * {@code expire} 内部状态机校验终态不可迁移，重复执行安全。</p>
 *
 * <p>后期可迁移 xxl-job：将 {@link #schedule()} 的调度注解替换为 xxl-job
 * 的 {@code @XxlJob}，核心执行逻辑 {@link #doReleaseExpired()} 无需改动。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExpiredReservationReleaseJob {

    private static final String LOCK_KEY = "inv:job:expire-reservation";

    /** 锁等待：拿不到立即放弃（另一实例正在执行） */
    private static final long LOCK_WAIT_MS = 0;

    /** 锁租期：覆盖单轮执行时长 */
    private static final long LOCK_LEASE_MS = 120_000;

    /** 单批扫描上限 */
    private static final int BATCH_SIZE = 100;

    private final RedissonClient redissonClient;

    private final ReservationRepository reservationRepository;

    private final ReservationCommandAppService reservationCommandAppService;

    /**
     * 每分钟执行一次过期预占释放。
     */
    @Scheduled(cron = "0 */1 * * * ?")
    public void schedule() {
        RLock lock = redissonClient.getLock(LOCK_KEY);
        boolean locked;
        try {
            locked = lock.tryLock(LOCK_WAIT_MS, LOCK_LEASE_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("[INVENTORY][JOB] 过期预占释放获取锁被中断，跳过本轮");
            return;
        }
        if (!locked) {
            log.info("[INVENTORY][JOB] 另一实例正在执行过期预占释放，跳过本轮");
            return;
        }
        try {
            doReleaseExpired();
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    /**
     * 核心执行逻辑：游标分页扫描 + 逐条 expire。
     * 单条失败不影响其他记录，下一轮调度自然重试。
     */
    private void doReleaseExpired() {
        long start = System.currentTimeMillis();
        long lastId = 0;
        int total = 0;
        int success = 0;
        int failed = 0;

        while (true) {
            List<StockReservation> batch = reservationRepository.scanExpiredReservations(lastId, BATCH_SIZE);
            if (batch.isEmpty()) {
                break;
            }
            for (StockReservation reservation : batch) {
                total++;
                try {
                    String idempotencyKey = "EXPIRE-" + reservation.getReservationNo();
                    reservationCommandAppService.expire(
                            reservation.getTenantId(),
                            reservation.getShopId(),
                            idempotencyKey,
                            reservation.getReservationNo());
                    success++;
                    log.info("[INVENTORY][JOB] 过期预占已释放 reservationNo={}", reservation.getReservationNo());
                } catch (Exception e) {
                    failed++;
                    log.warn("[INVENTORY][JOB] 过期预占释放失败 reservationNo={}: {}",
                            reservation.getReservationNo(), e.getMessage());
                }
            }
            // 游标推进到本批最大 id；不足一批说明已是最后一页
            lastId = batch.get(batch.size() - 1).getId();
            if (batch.size() < BATCH_SIZE) {
                break;
            }
        }

        long duration = System.currentTimeMillis() - start;
        log.info("[INVENTORY][JOB] 过期预占释放完成 total={} success={} failed={} duration={}ms",
                total, success, failed, duration);
    }
}
