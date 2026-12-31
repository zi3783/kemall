package com.kemall.seckill.preheat.domain.port;

import com.kemall.seckill.activity.domain.model.SeckillActivity;
import com.kemall.seckill.preheat.domain.model.SkuBucketPlan;
import com.kemall.seckill.skuquota.domain.model.SkuQuota;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * 秒杀库存存储端口：把配额方案物化到库存载体，或在停售时撤回。
 *
 * <p>实现方负责 Key 设计、编码、过期时间等存储细节；调用方只描述业务意图。</p>
 */
public interface SeckillStorePort {

    /**
     * 物化（幂等，可重复执行，等价于重置库存）。
     */
    Mono<Void> materialize(SeckillActivity activity, List<SkuBucketPlan> plans);

    /**
     * 撤回可售库存（保留扣减/补偿凭证供核账）。
     */
    Mono<Void> withdraw(SeckillActivity activity, List<SkuQuota> quotas);
}
