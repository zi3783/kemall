package com.kemall.seckill.preheat.infrastructure.redis;

import com.kemall.seckill.activity.domain.model.SeckillActivity;
import com.kemall.seckill.api.contract.SeckillRedisKeys;
import com.kemall.seckill.infrastructure.redis.SeckillKeyTtl;
import com.kemall.seckill.preheat.domain.model.SkuBucketPlan;
import com.kemall.seckill.preheat.domain.port.SeckillStorePort;
import com.kemall.seckill.skuquota.domain.model.SkuQuota;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RMapReactive;
import org.redisson.api.RSetReactive;
import org.redisson.api.RedissonReactiveClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 秒杀库存的 Redis 实现。
 *
 * <p>Key 设计、编码约定、TTL、Stream 登记等技术细节全部集中在此处：</p>
 * <ul>
 *   <li>{@code seckill:sku:{id}} 快照 Hash —— trade 读取，必须用默认 codec；</li>
 *   <li>{@code stock/capacity:{A:S:B{i}}} —— 纯数字字符串，供 Lua 直接读写；</li>
 *   <li>{@code seckill:streams} —— 登记 Stream Key，供消费侧/核账扫描。</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisSeckillStore implements SeckillStorePort {

    private final RedissonReactiveClient redissonReactiveClient;

    private final SeckillKeyTtl keyTtl;

    @Override
    public Mono<Void> materialize(SeckillActivity activity, List<SkuBucketPlan> plans) {
        Duration ttl = ttlOf(activity);
        return Flux.fromIterable(plans)
                .concatMap(plan -> writeSku(activity, plan, ttl))
                .then();
    }

    @Override
    public Mono<Void> withdraw(SeckillActivity activity, List<SkuQuota> quotas) {
        return Flux.fromIterable(quotas)
                .concatMap(quota -> {
                    List<String> keys = new ArrayList<>();
                    keys.add(SeckillRedisKeys.skuSnapshotKey(quota.getId()));
                    for (int bucket = 0; bucket < Math.max(quota.getBucketCount(), 1); bucket++) {
                        String tag = SeckillRedisKeys.bucketTag(activity.getId(), quota.getId(), bucket);
                        keys.add(SeckillRedisKeys.stockKey(tag));
                        keys.add(SeckillRedisKeys.capacityKey(tag));
                    }
                    return redissonReactiveClient.getKeys().delete(keys.toArray(String[]::new)).then();
                })
                .then()
                .doOnSuccess(ignored -> log.info("[SECKILL][PREHEAT] 已撤回活动库存 activityId={} skuCount={}",
                        activity.getId(), quotas.size()));
    }

    private Mono<Void> writeSku(SeckillActivity activity, SkuBucketPlan plan, Duration ttl) {
        SkuQuota quota = plan.quota();
        long activityId = activity.getId();
        long seckillSkuId = quota.getId();
        RMapReactive<String, String> snapshot = redissonReactiveClient.getMap(
                SeckillRedisKeys.skuSnapshotKey(seckillSkuId));
        Mono<Void> snapshotWrite = snapshot.putAll(snapshotFields(activity, quota, plan.bucketCount()))
                .then(snapshot.expire(ttl))
                .then();

        Mono<Void> bucketWrite = Flux.range(0, plan.bucketCount())
                .concatMap(bucket -> writeBucket(activityId, seckillSkuId, bucket, plan.stockOf(bucket), ttl))
                .then();

        int previousBucketCount = Math.max(quota.getBucketCount(), 1);
        Mono<Void> staleCleanup = plan.bucketCount() >= previousBucketCount
                ? Mono.empty()
                : deleteStaleBuckets(activityId, seckillSkuId, plan.bucketCount(), previousBucketCount);

        return staleCleanup
                .then(snapshotWrite)
                .then(bucketWrite)
                .doOnSuccess(ignored -> log.info("[SECKILL][PREHEAT] 物化完成 activityId={} seckillSkuId={} "
                                + "bucketCount={} quotaTotal={} ttl={}s",
                        activityId, seckillSkuId, plan.bucketCount(), plan.totalStock(), ttl.getSeconds()));
    }

    private Mono<Void> writeBucket(long activityId, long seckillSkuId, int bucket, int stock, Duration ttl) {
        String tag = SeckillRedisKeys.bucketTag(activityId, seckillSkuId, bucket);
        String value = String.valueOf(stock);
        RSetReactive<String> streams = redissonReactiveClient.getSet(SeckillRedisKeys.STREAMS_SET_KEY,
                StringCodec.INSTANCE);
        return redissonReactiveClient.<String>getBucket(SeckillRedisKeys.stockKey(tag), StringCodec.INSTANCE)
                .set(value, ttl)
                .then(redissonReactiveClient.<String>getBucket(SeckillRedisKeys.capacityKey(tag), StringCodec.INSTANCE)
                        .set(value, ttl))
                .then(streams.tryAdd(SeckillRedisKeys.streamKey(tag)))
                .then();
    }

    private Mono<Void> deleteStaleBuckets(long activityId, long seckillSkuId, int fromBucket, int toBucket) {
        List<String> keys = new ArrayList<>();
        for (int bucket = fromBucket; bucket < toBucket; bucket++) {
            String tag = SeckillRedisKeys.bucketTag(activityId, seckillSkuId, bucket);
            keys.add(SeckillRedisKeys.stockKey(tag));
            keys.add(SeckillRedisKeys.capacityKey(tag));
            keys.add(SeckillRedisKeys.streamKey(tag));
        }
        return redissonReactiveClient.getKeys().delete(keys.toArray(String[]::new)).then();
    }

    private Map<String, String> snapshotFields(SeckillActivity activity, SkuQuota quota, int bucketCount) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_TENANT_ID, String.valueOf(activity.getTenantId()));
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_SHOP_ID, String.valueOf(activity.getShopId()));
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_ACTIVITY_ID, String.valueOf(activity.getId()));
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_SECKILL_SKU_ID, String.valueOf(quota.getId()));
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_SKU_ID, String.valueOf(quota.getSkuId()));
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_SPU_ID, String.valueOf(quota.getSpuId()));
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_SKU_NAME, quota.getSkuName());
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_PRICE, String.valueOf(quota.getSeckillPrice()));
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_ORIGIN_PRICE, String.valueOf(quota.getOriginPrice()));
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_CURRENCY, quota.getCurrency());
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_START_AT, String.valueOf(epochMilli(activity.getStartAt())));
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_END_AT, String.valueOf(epochMilli(activity.getEndAt())));
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_STATUS, SeckillRedisKeys.SNAPSHOT_STATUS_ENABLED);
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_LIMIT_PER_USER, String.valueOf(quota.getLimitPerUser()));
        fields.put(SeckillRedisKeys.SNAPSHOT_FIELD_BUCKET_COUNT, String.valueOf(bucketCount));
        return fields;
    }

    private Duration ttlOf(SeckillActivity activity) {
        return keyTtl.forActivityEnd(activity.getEndAt().atZone(ZoneId.systemDefault()).toInstant());
    }

    private static long epochMilli(java.time.LocalDateTime time) {
        return time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
}
