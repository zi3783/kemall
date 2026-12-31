package com.kemall.seckill.purchase.infrastructure.redis;

import com.kemall.seckill.api.contract.SeckillRedisKeys;
import com.kemall.seckill.config.SeckillProperties;
import com.kemall.seckill.infrastructure.redis.SeckillKeyTtl;
import com.kemall.seckill.purchase.domain.model.BucketDeductOutcome;
import com.kemall.seckill.purchase.domain.model.SeckillDeductEvent;
import com.kemall.seckill.purchase.domain.model.SeckillSkuSnapshot;
import com.kemall.seckill.purchase.domain.port.StockBucketPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RScript;
import org.redisson.api.RScriptReactive;
import org.redisson.api.RedissonReactiveClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 库存桶适配器（Redis + Lua）。
 *
 * <p>职责：Key 构造、脚本参数组装（含 Stream 字段映射）、扣减凭证核实、同桶重试。
 * 上层只看到 {@link BucketDeductOutcome}，不感知 Redis 命令与字段名。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisStockBucketAdapter implements StockBucketPort {

    private final RScriptReactive seckillScript;

    private final SeckillScriptRegistry scripts;

    private final SeckillProperties properties;

    private final SeckillKeyTtl keyTtl;

    private final RedissonReactiveClient redissonReactiveClient;

    @Override
    public Mono<Integer> nextBucketStart(long activityId, long seckillSkuId, int bucketCount) {
        if (bucketCount <= 1) {
            return Mono.just(0);
        }
        return redissonReactiveClient.getAtomicLong(SeckillRedisKeys.routeKey(activityId, seckillSkuId))
                .incrementAndGet()
                .map(cursor -> (int) Math.floorMod(cursor, (long) bucketCount));
    }

    @Override
    public Mono<BucketDeductOutcome> deduct(SeckillSkuSnapshot snapshot, long userId, String requestNo,
                                            int bucketId, int quantity) {
        String deductId = SeckillRedisKeys.deductId(requestNo, bucketId);
        long ttlSeconds = keyTtl.secondsForActivityEnd(snapshot.endAt());
        SeckillDeductEvent event = new SeckillDeductEvent(snapshot.tenantId(), snapshot.shopId(), userId,
                snapshot.activityId(), snapshot.seckillSkuId(), snapshot.skuId(), quantity, requestNo, bucketId);
        return attemptDeduct(snapshot, bucketId, deductId, quantity, ttlSeconds, event, 0);
    }

    /**
     * 单次执行；异常视为结果未知，转入凭证核实。
     */
    private Mono<BucketDeductOutcome> attemptDeduct(SeckillSkuSnapshot snapshot, int bucketId, String deductId,
                                                    int quantity, long ttlSeconds, SeckillDeductEvent event,
                                                    int attempt) {
        return execute(snapshot, bucketId, deductId, quantity, ttlSeconds, event)
                .onErrorResume(e -> {
                    log.warn("[SECKILL][STOCK] 扣减结果未知 requestNo={} bucketId={} attempt={}: {}",
                            event.requestNo(), bucketId, attempt, e.getMessage());
                    return Mono.empty();
                })
                .switchIfEmpty(Mono.defer(() ->
                        verifyOrRetry(snapshot, bucketId, deductId, quantity, ttlSeconds, event, attempt)));
    }

    private Mono<BucketDeductOutcome> execute(SeckillSkuSnapshot snapshot, int bucketId, String deductId,
                                              int quantity, long ttlSeconds, SeckillDeductEvent event) {
        String tag = SeckillRedisKeys.bucketTag(snapshot.activityId(), snapshot.seckillSkuId(), bucketId);
        List<Object> keys = List.of(SeckillRedisKeys.stockKey(tag), SeckillRedisKeys.streamKey(tag),
                SeckillRedisKeys.deductKey(tag));
        List<Object> args = new ArrayList<>();
        args.add(deductId);
        args.add(String.valueOf(quantity));
        args.add(String.valueOf(ttlSeconds));
        args.add(SeckillRedisKeys.deductRecord(event.requestNo(), bucketId, quantity, System.currentTimeMillis()));
        args.add(String.valueOf(properties.getStream().getMaxLen()));
        args.addAll(streamFields(event, deductId));
        return seckillScript.<List<Object>>eval(RScript.Mode.READ_WRITE, scripts.stockDeduct(),
                        RScript.ReturnType.LIST, keys, args.toArray())
                .map(result -> toOutcome(result, quantity));
    }

    /**
     * 核实扣减凭证：已扣即视为成功；确认未扣才允许用同一 deductId 重试，超限则返回未知。
     */
    private Mono<BucketDeductOutcome> verifyOrRetry(SeckillSkuSnapshot snapshot, int bucketId, String deductId,
                                                    int quantity, long ttlSeconds, SeckillDeductEvent event,
                                                    int attempt) {
        return findDeductedQuantity(snapshot.activityId(), snapshot.seckillSkuId(), bucketId, deductId)
                .flatMap(found -> {
                    if (found.isPresent()) {
                        log.info("[SECKILL][STOCK] 核实到已扣减 requestNo={} deductId={} quantity={}",
                                event.requestNo(), deductId, found.get());
                        return Mono.just(BucketDeductOutcome.idempotent(found.get()));
                    }
                    int maxAttempts = Math.max(properties.getBucket().getMaxAttempts(), 1);
                    if (attempt + 1 >= maxAttempts) {
                        log.error("[SECKILL][STOCK] 扣减结果始终未知 requestNo={} deductId={}",
                                event.requestNo(), deductId);
                        return Mono.just(BucketDeductOutcome.unknown());
                    }
                    return attemptDeduct(snapshot, bucketId, deductId, quantity, ttlSeconds, event, attempt + 1);
                });
    }

    private Mono<Optional<Integer>> findDeductedQuantity(long activityId, long seckillSkuId, int bucketId,
                                                         String deductId) {
        String tag = SeckillRedisKeys.bucketTag(activityId, seckillSkuId, bucketId);
        return redissonReactiveClient.<String, String>getMap(SeckillRedisKeys.deductKey(tag), StringCodec.INSTANCE)
                .get(deductId)
                .map(deductRecord -> Optional.of(parseQuantity(deductRecord)))
                .defaultIfEmpty(Optional.empty())
                .onErrorResume(e -> {
                    log.warn("[SECKILL][STOCK] 查询扣减凭证失败 deductId={}: {}", deductId, e.getMessage());
                    return Mono.just(Optional.empty());
                });
    }

    /**
     * Stream 字段映射（消费侧契约，仅适配器可见）。
     */
    private static List<Object> streamFields(SeckillDeductEvent event, String deductId) {
        List<Object> fields = new ArrayList<>();
        putField(fields, SeckillRedisKeys.STREAM_FIELD_REQUEST_NO, event.requestNo());
        putField(fields, SeckillRedisKeys.STREAM_FIELD_DEDUCT_ID, deductId);
        putField(fields, SeckillRedisKeys.STREAM_FIELD_BUCKET_ID, String.valueOf(event.bucketId()));
        putField(fields, SeckillRedisKeys.STREAM_FIELD_TENANT_ID, String.valueOf(event.tenantId()));
        putField(fields, SeckillRedisKeys.STREAM_FIELD_SHOP_ID, String.valueOf(event.shopId()));
        putField(fields, SeckillRedisKeys.STREAM_FIELD_USER_ID, String.valueOf(event.userId()));
        putField(fields, SeckillRedisKeys.STREAM_FIELD_ACTIVITY_ID, String.valueOf(event.activityId()));
        putField(fields, SeckillRedisKeys.STREAM_FIELD_SECKILL_SKU_ID, String.valueOf(event.seckillSkuId()));
        putField(fields, SeckillRedisKeys.STREAM_FIELD_SKU_ID, String.valueOf(event.skuId()));
        putField(fields, SeckillRedisKeys.STREAM_FIELD_QUANTITY, String.valueOf(event.quantity()));
        return fields;
    }

    private static void putField(List<Object> fields, String name, String value) {
        fields.add(name);
        fields.add(value);
    }

    private BucketDeductOutcome toOutcome(List<Object> result, int quantity) {
        if (result == null || result.isEmpty() || !(result.get(0) instanceof Number codeNumber)) {
            log.error("[SECKILL][STOCK] 扣减返回为空 quantity={}", quantity);
            return BucketDeductOutcome.unknown();
        }
        int code = codeNumber.intValue();
        int deducted = result.size() > 1 && result.get(1) instanceof Number quantityNumber
                ? quantityNumber.intValue() : quantity;
        return switch (code) {
            case 0 -> BucketDeductOutcome.success(deducted);
            case 1 -> BucketDeductOutcome.idempotent(deducted);
            case 2 -> BucketDeductOutcome.insufficient();
            default -> {
                log.error("[SECKILL][STOCK] Key 类型异常 code={}", code);
                yield BucketDeductOutcome.abnormal();
            }
        };
    }

    private static int parseQuantity(String deductRecord) {
        if (deductRecord == null || deductRecord.isBlank()) {
            return 0;
        }
        String[] parts = deductRecord.split("\\|");
        if (parts.length < 3) {
            return 0;
        }
        try {
            return Integer.parseInt(parts[2]);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
