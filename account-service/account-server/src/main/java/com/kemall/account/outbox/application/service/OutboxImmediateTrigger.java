package com.kemall.account.outbox.application.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.TimeUnit;

/**
 * Outbox 立即投递触发器：业务事务提交后立刻投递账户事件，消除轮询延迟。
 *
 * <p>事务回滚时 afterCommit 不触发，outbox 与业务同滚，不会产生幽灵消息；
 * 立即投递失败或进程崩溃时消息仍留在 outbox，由定时扫描兜底。</p>
 *
 * <p>与定时任务共享 Redisson 锁 {@code account:job:outbox-dispatch}：同一时刻只有一个
 * 派发者（本表无租约列，靠锁保证不重复发送）。抢不到锁直接放弃，交定时兜底。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxImmediateTrigger {

    /** 与定时任务共享的分布式锁键 */
    public static final String LOCK_KEY = "account:job:outbox-dispatch";

    /** 单次立即投递最多处理的条数（积压交给定时扫描） */
    private static final int IMMEDIATE_MAX_MESSAGES = 300;

    /** 等待锁上限（毫秒）：虚拟线程等待成本低，短暂等待可吸收突发并发 */
    private static final long LOCK_WAIT_MILLIS = 2_000L;

    /** 锁租约（毫秒）：覆盖一轮投递的最坏耗时 */
    private static final long LOCK_LEASE_MILLIS = 120_000L;

    private final RedissonClient redissonClient;

    private final OutboxDispatchService outboxDispatchService;

    @Value("${account.outbox.immediate-dispatch-enabled:true}")
    private boolean enabled;

    /**
     * 触发立即投递：在活动事务中注册 afterCommit；无事务则直接异步执行。
     */
    public void trigger() {
        if (!enabled) {
            return;
        }
        try {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        startAsync();
                    }
                });
            } else {
                startAsync();
            }
        } catch (Exception e) {
            log.warn("[ACCOUNT][OUTBOX] 立即投递注册失败，交定时扫描兜底: {}", e.getMessage());
        }
    }

    private void startAsync() {
        try {
            Thread.ofVirtual().name("account-outbox-immediate").start(this::dispatchQuietly);
        } catch (Exception e) {
            log.warn("[ACCOUNT][OUTBOX] 立即投递线程启动失败，交定时扫描兜底: {}", e.getMessage());
        }
    }

    private void dispatchQuietly() {
        RLock lock = redissonClient.getLock(LOCK_KEY);
        boolean locked;
        try {
            locked = lock.tryLock(LOCK_WAIT_MILLIS, LOCK_LEASE_MILLIS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (!locked) {
            // 已有派发在跑：本轮放弃，未覆盖到的消息由定时扫描兜底
            return;
        }
        try {
            int processed = outboxDispatchService.dispatchDue(IMMEDIATE_MAX_MESSAGES);
            if (processed > 0) {
                log.info("[ACCOUNT][OUTBOX] 立即投递完成 processed={}", processed);
            }
        } catch (Exception e) {
            log.warn("[ACCOUNT][OUTBOX] 立即投递失败，交定时扫描兜底: {}", e.getMessage());
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
