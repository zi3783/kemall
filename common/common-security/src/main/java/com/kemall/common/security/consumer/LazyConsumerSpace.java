package com.kemall.common.security.consumer;

import com.kemall.common.contract.consumer.ConsumerSpaceContext;
import com.kemall.common.security.context.LoginUser;
import lombok.extern.slf4j.Slf4j;

import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 懒加载消费者空间上下文：仅在首次被访问（{@link #get()} / {@link #optional()}）时，
 * 触发 {@link ConsumerSpaceLoader} 从 Redis 加载，并缓存到当前请求结束。
 * <p>
 * 设计对齐 {@code LazyAuthoritySet}：未使用消费者空间的接口零 Redis 开销，
 * 同一请求内多次访问只加载一次；加载失败降级为无上下文（fail-close）。
 * <p>
 * 加载过程为阻塞 I/O（Redis），因此使用 {@link ReentrantLock} 而非 {@code synchronized}
 * ——虚拟线程场景下 synchronized 中的阻塞 I/O 会钉住载体线程（JDK 21）。
 */
@Slf4j
public class LazyConsumerSpace {

    private final ConsumerSpaceLoader loader;
    private final LoginUser user;

    private final ReentrantLock lock = new ReentrantLock();

    private volatile ConsumerSpaceContext delegate;
    private volatile boolean loaded;

    public LazyConsumerSpace(ConsumerSpaceLoader loader, LoginUser user) {
        this.loader = loader;
        this.user = user;
    }

    /**
     * 当前消费者空间上下文；首次调用触发加载，无上下文返回 null。
     */
    public ConsumerSpaceContext get() {
        if (loaded) {
            return delegate;
        }
        lock.lock();
        try {
            if (loaded) {
                return delegate;
            }
            ConsumerSpaceContext resolved = null;
            try {
                resolved = loader.load(user);
            } catch (Exception e) {
                log.warn("[SEC] 懒加载消费者空间上下文异常 sessionId={}，降级为无上下文: {}",
                        user == null ? null : user.getSessionId(), e.getMessage());
            }
            delegate = resolved;
            loaded = true;
            return delegate;
        } finally {
            lock.unlock();
        }
    }

    public Optional<ConsumerSpaceContext> optional() {
        return Optional.ofNullable(get());
    }

    /**
     * 是否已完成加载（未访问过时为 false）。
     */
    public boolean isLoaded() {
        return loaded;
    }
}
