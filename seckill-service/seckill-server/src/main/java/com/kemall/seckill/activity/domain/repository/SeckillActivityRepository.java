package com.kemall.seckill.activity.domain.repository;

import com.kemall.seckill.activity.domain.model.SeckillActivity;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 秒杀活动仓储（仅配置持久化，抢购主链路不访问）。
 */
public interface SeckillActivityRepository {

    Mono<SeckillActivity> insert(SeckillActivity activity);

    /**
     * 乐观锁更新：{@code WHERE id = ? AND version = expectedVersion}。
     *
     * @return true 表示更新成功，false 表示版本冲突
     */
    Mono<Boolean> update(SeckillActivity next, int expectedVersion);

    Mono<SeckillActivity> findById(long id);

    Flux<SeckillActivity> findPage(long tenantId, long shopId, Integer status, long offset, long limit);

    Mono<Long> count(long tenantId, long shopId, Integer status);
}
