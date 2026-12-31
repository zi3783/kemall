package com.kemall.seckill.purchase.domain.port;

import com.kemall.seckill.purchase.domain.model.SeckillSkuSnapshot;
import reactor.core.publisher.Mono;

import java.util.Optional;

/**
 * 秒杀商品读取端口（实现方决定数据来自 Redis 快照还是其他介质）。
 */
public interface SkuSnapshotPort {

    Mono<Optional<SeckillSkuSnapshot>> find(long seckillSkuId);
}
