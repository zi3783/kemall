package com.kemall.seckill.purchase.domain.service;

import com.kemall.seckill.error.SeckillBusinessException;
import com.kemall.seckill.error.SeckillErrorCode;
import com.kemall.seckill.purchase.domain.model.BucketDeductOutcome;
import com.kemall.seckill.purchase.domain.model.BucketDeductStatus;
import com.kemall.seckill.purchase.domain.model.SeckillSkuSnapshot;

import java.time.Instant;
import java.util.Map;

/**
 * 抢购业务规则（纯领域逻辑，不依赖任何存储与框架）。
 */
public final class SeckillSalePolicy {

    private SeckillSalePolicy() {
    }

    /**
     * 校验能否发起抢购：启用状态、可售窗口、单人限购。
     */
    public static void assertPurchasable(SeckillSkuSnapshot snapshot, int quantity, Instant now) {
        if (!snapshot.enabled()) {
            throw new SeckillBusinessException(SeckillErrorCode.SECKILL_SKU_NOT_ON_SALE,
                    Map.<String, Object>of("seckillSkuId", snapshot.seckillSkuId()));
        }
        if (now.isBefore(snapshot.startAt())) {
            throw new SeckillBusinessException(SeckillErrorCode.SECKILL_NOT_STARTED,
                    Map.<String, Object>of("startAt", snapshot.startAt().toString()));
        }
        if (!now.isBefore(snapshot.endAt())) {
            throw new SeckillBusinessException(SeckillErrorCode.SECKILL_ENDED,
                    Map.<String, Object>of("endAt", snapshot.endAt().toString()));
        }
        if (quantity > snapshot.limitPerUser()) {
            throw new SeckillBusinessException(SeckillErrorCode.SECKILL_LIMIT_EXCEEDED,
                    Map.<String, Object>of("limitPerUser", snapshot.limitPerUser(), "quantity", quantity));
        }
    }

    /**
     * 是否允许换到下一个库存桶：只有「桶库存不足」可以换。
     *
     * <p>结果未知时换桶会导致重复扣减，因此必须留在原桶核实。</p>
     */
    public static boolean shouldTryNextBucket(BucketDeductOutcome outcome) {
        return outcome.status() == BucketDeductStatus.INSUFFICIENT;
    }
}
