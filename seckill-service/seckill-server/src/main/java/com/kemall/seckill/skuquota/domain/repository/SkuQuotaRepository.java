package com.kemall.seckill.skuquota.domain.repository;

import com.kemall.seckill.skuquota.domain.model.SkuQuota;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 秒杀商品配额仓储。
 */
public interface SkuQuotaRepository {

    Mono<SkuQuota> insert(SkuQuota quota);

    /**
     * 乐观锁更新配置。
     */
    Mono<Boolean> update(SkuQuota next, int expectedVersion);

    /**
     * 预热时回写库存桶数量（幂等，不参与版本校验）。
     */
    Mono<Boolean> updateBucketCount(long id, int bucketCount);

    Mono<SkuQuota> findById(long id);

    Flux<SkuQuota> findByActivityId(long activityId);

    Flux<SkuQuota> findEnabledByActivityId(long activityId);

    Mono<Boolean> existsByActivityIdAndSkuId(long activityId, long skuId);
}
