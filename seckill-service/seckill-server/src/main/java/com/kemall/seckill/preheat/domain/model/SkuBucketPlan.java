package com.kemall.seckill.preheat.domain.model;

import com.kemall.seckill.skuquota.domain.model.SkuQuota;

import java.util.List;

/**
 * 单个秒杀商品的库存桶切分方案。
 *
 * @param quota        配额配置
 * @param bucketStocks 每个桶的初始库存，长度即桶数，求和等于 {@code quota.quotaTotal}
 */
public record SkuBucketPlan(SkuQuota quota, List<Integer> bucketStocks) {

    public int bucketCount() {
        return bucketStocks.size();
    }

    public int totalStock() {
        return bucketStocks.stream().mapToInt(Integer::intValue).sum();
    }

    public int stockOf(int bucketId) {
        return bucketStocks.get(bucketId);
    }
}
