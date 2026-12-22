package com.kemall.aftersale.outbox.application.job;

import com.kemall.aftersale.outbox.application.service.OutboxDispatchService;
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
 * <p>正常路径由 {@link com.kemall.aftersale.outbox.application.service.OutboxImmediateTrigger}
 * 在本地事务提交后立即投递；本任务周期补扫一次，负责立即投递失败后的重试、
 * 以及实例崩溃遗留「发送中」消息在 locked_until 租约到期后的接管。</p>
 *
 * <p>并发控制：Redisson 分布式锁 {@code aftersale:job:outbox-dispatch} 保证多实例单轮互斥；
 * 单条消息的抢占与重试见 {@link OutboxDispatchService}。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxDispatchJob {

    private static final String LOCK_KEY = "aftersale:job:outbox-dispatch";

    private final RedissonClient redissonClient;

    private final OutboxDispatchService outboxDispatchService;

    @Scheduled(fixedDelayString = "${aftersale.outbox.dispatch-interval-millis:30000}", initialDelay = 15_000)
    public void schedule() {
        RLock lock = redissonClient.getLock(LOCK_KEY);
        boolean locked;
        try {
            locked = lock.tryLock(0, 120_000, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (!locked) {
            return;
        }
        try {
            outboxDispatchService.dispatchDueAll();
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
