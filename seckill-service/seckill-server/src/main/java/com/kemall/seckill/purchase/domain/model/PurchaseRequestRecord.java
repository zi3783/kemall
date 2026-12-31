package com.kemall.seckill.purchase.domain.model;

import java.time.Instant;

/**
 * 抢购请求的业务明细（幂等回放与结果查询的唯一依据）。
 *
 * @param quantity  成功时是实际扣减数量，未成功时为请求数量
 * @param bucketId  命中的库存桶，未成功时为空
 * @param message   失败原因，成功时为空
 */
public record PurchaseRequestRecord(long activityId,
                                    long seckillSkuId,
                                    long skuId,
                                    int quantity,
                                    Integer bucketId,
                                    String message,
                                    Instant updatedAt) {

    public PurchaseRequestRecord withResult(int quantity, Integer bucketId, String message) {
        return new PurchaseRequestRecord(activityId, seckillSkuId, skuId, quantity, bucketId, message, Instant.now());
    }
}
