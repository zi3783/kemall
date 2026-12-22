package com.kemall.account.outbox.application.job;

import com.kemall.account.outbox.application.service.OutboxDispatchService;
import com.kemall.account.outbox.application.service.OutboxImmediateTrigger;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Outbox 到期消息投递定时任务（兜底通道）。
 *
 * <p>正常路径由 {@link OutboxImmediateTrigger} 在事务提交后立即投递；本任务周期补扫，
 * 负责立即投递失败后的重试、退避到期重试，以及实例崩溃遗留消息的续投（at-least-once）。</p>
 *
 * <p>多实例互斥：Redisson 锁 {@code account:job:outbox-dispatch}（与立即投递共享）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxDispatchJob {

    private static final long LOCK_LEASE_MILLIS = 120_000L;

    private final RedissonClient redissonClient;

    private final OutboxDispatchService outboxDispatchService;

    @Scheduled(fixedDelayString = "${account.outbox.dispatch-interval-millis:30000}", initialDelay = 15_000)
    public void schedule() {
        RLock lock = redissonClient.getLock(OutboxImmediateTrigger.LOCK_KEY);
        boolean locked;
        try {
            locked = lock.tryLock(0, LOCK_LEASE_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (!locked) {
            return;
        }
        try {
            outboxDispatchService.dispatchDueAll();
            outboxDispatchService.alertIfFailedExceeded();
        } catch (Exception e) {
            log.warn("[ACCOUNT][OUTBOX] 定时投递异常: {}", e.getMessage());
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
