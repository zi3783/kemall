package com.kemall.trace.outbox.application.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Outbox 立即投递触发器：业务事务提交后立刻投递到期事件，消除 30 秒轮询延迟。
 *
 * <p>时序：</p>
 * <pre>
 * 业务事务内写 outbox（不丢保证不变）
 *       ↓ afterCommit（事务回滚则不触发 → 不会产生幽灵消息）
 * 本实例虚拟线程 → 非阻塞抢本实例派发锁 → OutboxDispatchService.dispatchDue
 *       ↓ 失败 / 进程崩溃
 * 30 秒定时扫描兜底（逻辑不变）
 * </pre>
 *
 * <p>本类不与定时任务争抢 Redisson 分布式锁：定时任务持锁可达 120 秒，
 * 争抢会把立即投递拖成秒级阻塞；正确性由 {@code markDispatching} 的行级
 * 原子抢占保证，锁只用于减少本实例内的重复扫描。</p>
 *
 * <p>任何异常都被吞掉并记 warn：立即投递是尽力而为的加速通道，绝不回滚业务事务。</p>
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

    @Value("${trace.outbox.immediate-dispatch-enabled:true}")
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
            log.warn("[TRACE][OUTBOX] 立即投递注册失败，交定时扫描兜底: {}", e.getMessage());
        }
    }

    private void startAsync() {
        try {
            Thread.ofVirtual().name("outbox-immediate").start(this::dispatchQuietly);
        } catch (Exception e) {
            log.warn("[TRACE][OUTBOX] 立即投递线程启动失败，交定时扫描兜底: {}", e.getMessage());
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
                log.info("[TRACE][OUTBOX] 立即投递完成 processed={}", processed);
            }
        } catch (Exception e) {
            log.warn("[TRACE][OUTBOX] 立即投递失败，交定时扫描兜底: {}", e.getMessage());
        } finally {
            immediateLock.unlock();
        }
    }
}
