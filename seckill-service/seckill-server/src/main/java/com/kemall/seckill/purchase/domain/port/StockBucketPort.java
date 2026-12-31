package com.kemall.seckill.purchase.domain.port;

import com.kemall.seckill.purchase.domain.model.BucketDeductOutcome;
import com.kemall.seckill.purchase.domain.model.SeckillSkuSnapshot;
import reactor.core.publisher.Mono;

/**
 * 库存桶端口。
 *
 * <p>该端口保证「同一请求在同一桶内只扣减一次」：
 * 实现方在结果未知时必须先用同一请求标识核实扣减凭证，确认未扣才可重试，
 * 多次尝试仍未确认则返回 {@code UNKNOWN}，由上层保持请求处理中交由核账收敛。</p>
 */
public interface StockBucketPort {

    /**
     * 取本次请求的桶轮询起点，使并发请求在桶之间均匀分散。
     */
    Mono<Integer> nextBucketStart(long activityId, long seckillSkuId, int bucketCount);

    /**
     * 对指定库存桶扣减。
     */
    Mono<BucketDeductOutcome> deduct(SeckillSkuSnapshot snapshot, long userId, String requestNo, int bucketId, int quantity);
}
