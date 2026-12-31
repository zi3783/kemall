package com.kemall.seckill.purchase.infrastructure.redis;

import com.kemall.seckill.api.contract.SeckillRedisKeys;
import com.kemall.seckill.api.contract.SeckillRequestStatus;
import com.kemall.seckill.config.SeckillProperties;
import com.kemall.seckill.purchase.domain.model.PurchaseRequestRecord;
import com.kemall.seckill.purchase.domain.port.PurchaseRequestStorePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RMapReactive;
import org.redisson.api.RedissonReactiveClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 抢购请求存储适配器。
 *
 * <p>编码约定：请求状态与明细使用 Redisson 默认 codec，保证 trade 消费侧（同样默认 codec）
 * 能读到 {@code "1"}。状态码字符串、TTL、Hash 字段名等细节全部收敛在此处。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisPurchaseRequestStore implements PurchaseRequestStorePort {

    private final RedissonReactiveClient redissonReactiveClient;

    private final SeckillProperties properties;

    @Override
    public Mono<Boolean> claim(String requestNo) {
        return redissonReactiveClient.<String>getBucket(SeckillRedisKeys.requestKey(requestNo))
                .setIfAbsent(SeckillRequestStatus.PROCESSING.code(), statusTtl());
    }

    @Override
    public Mono<Optional<SeckillRequestStatus>> findStatus(String requestNo) {
        return redissonReactiveClient.<String>getBucket(SeckillRedisKeys.requestKey(requestNo))
                .get()
                .map(SeckillRequestStatus::of)
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty());
    }

    @Override
    public Mono<Void> markStatus(String requestNo, SeckillRequestStatus status) {
        return redissonReactiveClient.<String>getBucket(SeckillRedisKeys.requestKey(requestNo))
                .set(status.code(), statusTtl());
    }

    @Override
    public Mono<Void> saveRecord(String requestNo, PurchaseRequestRecord requestRecord) {
        RMapReactive<String, String> detail = redissonReactiveClient.getMap(
                SeckillRedisKeys.requestDetailKey(requestNo));
        return detail.putAll(toFields(requestRecord)).then(detail.expire(statusTtl())).then();
    }

    @Override
    public Mono<Optional<PurchaseRequestRecord>> findRecord(String requestNo) {
        return redissonReactiveClient.<String, String>getMap(SeckillRedisKeys.requestDetailKey(requestNo))
                .readAllMap()
                .map(this::toRecord)
                .map(Optional::ofNullable)
                .defaultIfEmpty(Optional.empty())
                .onErrorResume(e -> {
                    log.warn("[SECKILL][REQUEST] 读取请求明细失败 requestNo={}: {}", requestNo, e.getMessage());
                    return Mono.just(Optional.empty());
                });
    }

    private Duration statusTtl() {
        return Duration.ofSeconds(properties.getRequest().getStatusTtlSeconds());
    }

    private static Map<String, String> toFields(PurchaseRequestRecord requestRecord) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(SeckillRedisKeys.DETAIL_FIELD_ACTIVITY_ID, String.valueOf(requestRecord.activityId()));
        fields.put(SeckillRedisKeys.DETAIL_FIELD_SECKILL_SKU_ID, String.valueOf(requestRecord.seckillSkuId()));
        fields.put(SeckillRedisKeys.DETAIL_FIELD_SKU_ID, String.valueOf(requestRecord.skuId()));
        fields.put(SeckillRedisKeys.DETAIL_FIELD_QUANTITY, String.valueOf(requestRecord.quantity()));
        if (requestRecord.bucketId() != null) {
            fields.put(SeckillRedisKeys.DETAIL_FIELD_BUCKET_ID, String.valueOf(requestRecord.bucketId()));
        }
        if (requestRecord.message() != null) {
            fields.put(SeckillRedisKeys.DETAIL_FIELD_MESSAGE, requestRecord.message());
        }
        fields.put(SeckillRedisKeys.DETAIL_FIELD_UPDATED_AT, String.valueOf(requestRecord.updatedAt().toEpochMilli()));
        return fields;
    }

    private PurchaseRequestRecord toRecord(Map<String, String> fields) {
        if (fields == null || fields.isEmpty()) {
            return null;
        }
        String bucketId = fields.get(SeckillRedisKeys.DETAIL_FIELD_BUCKET_ID);
        long updatedAt = parseLong(fields.get(SeckillRedisKeys.DETAIL_FIELD_UPDATED_AT));
        return new PurchaseRequestRecord(
                parseLong(fields.get(SeckillRedisKeys.DETAIL_FIELD_ACTIVITY_ID)),
                parseLong(fields.get(SeckillRedisKeys.DETAIL_FIELD_SECKILL_SKU_ID)),
                parseLong(fields.get(SeckillRedisKeys.DETAIL_FIELD_SKU_ID)),
                (int) parseLong(fields.get(SeckillRedisKeys.DETAIL_FIELD_QUANTITY)),
                bucketId == null ? null : (int) parseLong(bucketId),
                fields.get(SeckillRedisKeys.DETAIL_FIELD_MESSAGE),
                updatedAt <= 0 ? Instant.now() : Instant.ofEpochMilli(updatedAt));
    }

    private static long parseLong(String value) {
        if (value == null || value.isBlank()) {
            return 0L;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
