package com.kemall.seckill.purchase.domain.port;

import com.kemall.seckill.purchase.domain.model.QuotaReserveResult;
import reactor.core.publisher.Mono;

import java.time.Instant;

/**
 * 限购额度端口：预占、确认、释放。
 *
 * <p>三个动作都必须并发安全且幂等；实现方负责分片路由与存储细节，
 * 调用方只关心业务语义。</p>
 */
public interface LimitQuotaPort {

    /**
     * 预占额度。
     *
     * @param activityEndAt 活动结束时间，实现方可据此推导数据保留期
     */
    Mono<QuotaReserveResult> reserve(long activityId, long seckillSkuId, long userId, String requestNo,
                                     int quantity, int limitPerUser, Instant activityEndAt);

    /**
     * 按实际扣减数量确认限购。
     *
     * @return 实际落账的购买数量
     */
    Mono<Integer> confirm(long activityId, long seckillSkuId, long userId, String requestNo, int actualQuantity);

    /**
     * 释放预占（仅在确定没有发生库存扣减时调用）。
     */
    Mono<Void> release(long activityId, long seckillSkuId, long userId, String requestNo);
}
