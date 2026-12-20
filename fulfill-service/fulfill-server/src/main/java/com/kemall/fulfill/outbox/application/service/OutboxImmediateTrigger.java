package com.kemall.fulfill.outbox.application.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Outbox 立即投递触发器：履约单创建/发货事件在本地事务提交后立刻投递，
 * 消除 30 秒轮询延迟（交易侧履约进度推进随之变为毫秒级）。
 *
 * <p>事务回滚时 afterCommit 不触发，outbox 与业务同滚，不会产生幽灵消息；
 * 立即投递失败或进程崩溃时消息仍留在 outbox，由 30 秒定时扫描兜底。</p>
 *
 * <p>不争抢定时任务的 Redisson 锁（其持锁可达 120 秒），正确性由
 * {@code markDispatching} 行级原子抢占 + locked_until 租约保证；
 * 本实例锁仅用于减少重复扫描。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxImmediateTrigger {

    /** 单次立即投递最多处理的条数（积压交给定时扫描） */
    private static final int IMMEDIATE_MAX_MESSAGES = 300;

    /** 本实例派发互斥等待上限：虚拟线程等待成本极低，短暂等待可覆盖突发并发 */
    private static final long LOCK_WAIT_MILLIS = 2_000;

    private final OutboxDispatchService outboxDispatchService;

    /** 本实例立即投递互斥锁（非公平、可重入；抢不到直接放弃，交定时兜底） */
    private final ReentrantLock immediateLock = new ReentrantLock();

    @Value("${fulfill.outbox.immediate-dispatch-enabled:true}")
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
            log.warn("[FULFILL][OUTBOX] 立即投递注册失败，交定时扫描兜底: {}", e.getMessage());
        }
    }

    private void startAsync() {
        try {
            Thread.ofVirtual().name("outbox-immediate").start(this::dispatchQuietly);
        } catch (Exception e) {
            log.warn("[FULFILL][OUTBOX] 立即投递线程启动失败，交定时扫描兜底: {}", e.getMessage());
        }
    }

    private void dispatchQuietly() {
        boolean locked;
        try {
            locked = immediateLock.tryLock(LOCK_WAIT_MILLIS, TimeUnit.MILLISECONDS);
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
                log.info("[FULFILL][OUTBOX] 立即投递完成 processed={}", processed);
            }
        } catch (Exception e) {
            log.warn("[FULFILL][OUTBOX] 立即投递失败，交定时扫描兜底: {}", e.getMessage());
        } finally {
            immediateLock.unlock();
        }
    }
}
