package com.kemall.seckill.preheat.domain.service;

import com.kemall.seckill.preheat.domain.model.SkuBucketPlan;
import com.kemall.seckill.skuquota.domain.model.SkuQuota;

import java.util.ArrayList;
import java.util.List;

/**
 * 库存桶切分规则（纯计算）。
 *
 * <p>桶数 = {@code min(ceil(quotaTotal / maxPerBucket), maxBucketCount)}，
 * 配额按桶均分，余数分摊到前面的桶，保证各桶之和恒等于配额总量。</p>
 */
public final class BucketQuotaSplitter {

    private BucketQuotaSplitter() {
    }

    public static SkuBucketPlan split(SkuQuota quota, int maxPerBucket, int maxBucketCount) {
        int total = quota.getQuotaTotal();
        int perBucket = Math.max(maxPerBucket, 1);
        int bucketCount = Math.min(Math.max((total + perBucket - 1) / perBucket, 1), Math.max(maxBucketCount, 1));
        int base = total / bucketCount;
        int remainder = total % bucketCount;
        List<Integer> stocks = new ArrayList<>(bucketCount);
        for (int bucket = 0; bucket < bucketCount; bucket++) {
            stocks.add(base + (bucket < remainder ? 1 : 0));
        }
        return new SkuBucketPlan(quota, stocks);
    }
}
