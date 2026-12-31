package com.kemall.seckill.purchase.infrastructure.redis;

import com.kemall.seckill.api.contract.SeckillRedisKeys;
import com.kemall.seckill.purchase.domain.model.SeckillSkuSnapshot;
import com.kemall.seckill.purchase.domain.port.SkuSnapshotPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonReactiveClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * 快照读取适配器：把 {@code seckill:sku:{id}} Hash 转换为领域对象。
 *
 * <p>使用 Redisson 默认 codec，与 trade 消费侧读取同一份数据。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisSkuSnapshotAdapter implements SkuSnapshotPort {

    private final RedissonReactiveClient redissonReactiveClient;

    @Override
    public Mono<Optional<SeckillSkuSnapshot>> find(long seckillSkuId) {
        return redissonReactiveClient.<String, String>getMap(SeckillRedisKeys.skuSnapshotKey(seckillSkuId))
                .readAllMap()
                .map(this::toSnapshot)
                .map(Optional::ofNullable)
                .defaultIfEmpty(Optional.empty())
                .onErrorResume(e -> {
                    log.warn("[SECKILL][SNAPSHOT] 读取秒杀商品快照失败 seckillSkuId={}: {}", seckillSkuId, e.getMessage());
                    return Mono.just(Optional.empty());
                });
    }

    private SeckillSkuSnapshot toSnapshot(Map<String, String> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        try {
            return new SeckillSkuSnapshot(
                    Long.parseLong(values.get(SeckillRedisKeys.SNAPSHOT_FIELD_TENANT_ID)),
                    Long.parseLong(values.get(SeckillRedisKeys.SNAPSHOT_FIELD_SHOP_ID)),
                    Long.parseLong(values.get(SeckillRedisKeys.SNAPSHOT_FIELD_ACTIVITY_ID)),
                    Long.parseLong(values.get(SeckillRedisKeys.SNAPSHOT_FIELD_SECKILL_SKU_ID)),
                    Long.parseLong(values.get(SeckillRedisKeys.SNAPSHOT_FIELD_SKU_ID)),
                    Long.parseLong(values.getOrDefault(SeckillRedisKeys.SNAPSHOT_FIELD_SPU_ID, "0")),
                    values.getOrDefault(SeckillRedisKeys.SNAPSHOT_FIELD_SKU_NAME, ""),
                    Long.parseLong(values.get(SeckillRedisKeys.SNAPSHOT_FIELD_PRICE)),
                    Long.parseLong(values.getOrDefault(SeckillRedisKeys.SNAPSHOT_FIELD_ORIGIN_PRICE, "0")),
                    values.get(SeckillRedisKeys.SNAPSHOT_FIELD_CURRENCY),
                    Instant.ofEpochMilli(Long.parseLong(values.get(SeckillRedisKeys.SNAPSHOT_FIELD_START_AT))),
                    Instant.ofEpochMilli(Long.parseLong(values.get(SeckillRedisKeys.SNAPSHOT_FIELD_END_AT))),
                    SeckillRedisKeys.SNAPSHOT_STATUS_ENABLED.equals(
                            values.getOrDefault(SeckillRedisKeys.SNAPSHOT_FIELD_STATUS, "0")),
                    Integer.parseInt(values.getOrDefault(SeckillRedisKeys.SNAPSHOT_FIELD_LIMIT_PER_USER, "1")),
                    Integer.parseInt(values.getOrDefault(SeckillRedisKeys.SNAPSHOT_FIELD_BUCKET_COUNT, "1")));
        } catch (RuntimeException e) {
            log.warn("[SECKILL][SNAPSHOT] 秒杀商品快照解析失败 values={}", values, e);
            return null;
        }
    }
}
