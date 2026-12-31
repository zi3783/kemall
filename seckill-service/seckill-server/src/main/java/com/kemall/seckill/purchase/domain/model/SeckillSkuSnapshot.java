package com.kemall.seckill.purchase.domain.model;

import java.time.Instant;

/**
 * 秒杀商品（业务视图）。
 *
 * <p>只表达售卖语义：是否启用、是否在可售窗口、限购数量、桶数量。
 * 存储介质、Key 命名、时间编码等细节由外层适配器负责转换。</p>
 */
public record SeckillSkuSnapshot(long tenantId,
                                 long shopId,
                                 long activityId,
                                 long seckillSkuId,
                                 long skuId,
                                 long spuId,
                                 String skuName,
                                 long price,
                                 long originPrice,
                                 String currency,
                                 Instant startAt,
                                 Instant endAt,
                                 boolean enabled,
                                 int limitPerUser,
                                 int bucketCount) {

    /**
     * 当前是否处于可售状态（启用且在 [startAt, endAt) 内）。
     */
    public boolean sellingAt(Instant now) {
        return enabled && !now.isBefore(startAt) && now.isBefore(endAt);
    }
}
