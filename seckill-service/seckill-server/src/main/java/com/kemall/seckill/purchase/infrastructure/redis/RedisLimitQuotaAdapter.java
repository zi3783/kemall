package com.kemall.seckill.purchase.infrastructure.redis;

import com.kemall.seckill.api.contract.SeckillRedisKeys;
import com.kemall.seckill.config.SeckillProperties;
import com.kemall.seckill.error.SeckillBusinessException;
import com.kemall.seckill.error.SeckillErrorCode;
import com.kemall.seckill.infrastructure.redis.SeckillKeyTtl;
import com.kemall.seckill.purchase.domain.model.QuotaReserveResult;
import com.kemall.seckill.purchase.domain.port.LimitQuotaPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RScript;
import org.redisson.api.RScriptReactive;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

/**
 * 限购额度适配器（Redis + Lua）。
 *
 * <p>技术细节全部收敛在此处：分片路由（{@code crc32(userId) % lockSlots}）、Key 构造、
 * 预占 TTL、脚本参数与返回值解析。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisLimitQuotaAdapter implements LimitQuotaPort {

    private final RScriptReactive seckillScript;

    private final SeckillScriptRegistry scripts;

    private final SeckillProperties properties;

    private final SeckillKeyTtl keyTtl;

    @Override
    public Mono<QuotaReserveResult> reserve(long activityId, long seckillSkuId, long userId, String requestNo,
                                            int quantity, int limitPerUser, Instant activityEndAt) {
        String tag = SeckillRedisKeys.limitTag(activityId, seckillSkuId, slotOf(userId));
        List<Object> keys = List.of(SeckillRedisKeys.limitUsedKey(tag),
                SeckillRedisKeys.limitReservationKey(tag), SeckillRedisKeys.limitCountKey(tag));
        String ttlSeconds = String.valueOf(keyTtl.secondsForActivityEnd(activityEndAt));
        return seckillScript.<List<Object>>eval(RScript.Mode.READ_WRITE, scripts.limitReserve(),
                        RScript.ReturnType.LIST, keys,
                        requestNo, String.valueOf(userId), String.valueOf(quantity),
                        String.valueOf(limitPerUser), ttlSeconds, String.valueOf(System.currentTimeMillis()))
                .map(result -> toReserveResult(result, quantity));
    }

    @Override
    public Mono<Integer> confirm(long activityId, long seckillSkuId, long userId, String requestNo,
                                 int actualQuantity) {
        String tag = SeckillRedisKeys.limitTag(activityId, seckillSkuId, slotOf(userId));
        List<Object> keys = List.of(SeckillRedisKeys.limitUsedKey(tag),
                SeckillRedisKeys.limitCountKey(tag), SeckillRedisKeys.limitReservationKey(tag));
        return seckillScript.<List<Object>>eval(RScript.Mode.READ_WRITE, scripts.limitConfirm(),
                        RScript.ReturnType.LIST, keys, requestNo, String.valueOf(actualQuantity),
                        String.valueOf(System.currentTimeMillis()))
                .map(result -> {
                    long code = first(result);
                    if (code != 0L) {
                        log.error("[SECKILL][LIMIT] 确认失败 requestNo={} code={}", requestNo, code);
                        throw new SeckillBusinessException(SeckillErrorCode.LIMIT_STATE_ABNORMAL,
                                Map.<String, Object>of("requestNo", requestNo, "code", code));
                    }
                    return (int) second(result, actualQuantity);
                });
    }

    @Override
    public Mono<Void> release(long activityId, long seckillSkuId, long userId, String requestNo) {
        String tag = SeckillRedisKeys.limitTag(activityId, seckillSkuId, slotOf(userId));
        List<Object> keys = List.of(SeckillRedisKeys.limitCountKey(tag), SeckillRedisKeys.limitReservationKey(tag));
        return seckillScript.<List<Object>>eval(RScript.Mode.READ_WRITE, scripts.limitRelease(),
                        RScript.ReturnType.LIST, keys, requestNo, String.valueOf(System.currentTimeMillis()))
                .doOnNext(result -> {
                    long code = first(result);
                    if (code != 0L && code != 2L) {
                        log.warn("[SECKILL][LIMIT] 释放被拒绝（可能已确认） requestNo={} code={}", requestNo, code);
                    }
                })
                .then();
    }

    private QuotaReserveResult toReserveResult(List<Object> result, int quantity) {
        long code = first(result);
        if (code == 0L) {
            return QuotaReserveResult.reserved((int) second(result, quantity));
        }
        if (code == 1L) {
            return QuotaReserveResult.exceeded();
        }
        log.error("[SECKILL][LIMIT] 预占异常 code={}", code);
        throw new SeckillBusinessException(SeckillErrorCode.LIMIT_STATE_ABNORMAL,
                Map.<String, Object>of("code", code));
    }

    /**
     * 用户限购槽路由：槽数固定，用户路由不随扩缩容漂移。
     */
    private int slotOf(long userId) {
        int slots = Math.max(properties.getLockSlots(), 1);
        CRC32 crc32 = new CRC32();
        crc32.update(Long.toString(userId).getBytes(StandardCharsets.UTF_8));
        return (int) (crc32.getValue() % slots);
    }

    private static long first(List<Object> result) {
        if (result == null || result.isEmpty() || !(result.get(0) instanceof Number number)) {
            throw new SeckillBusinessException(SeckillErrorCode.LIMIT_STATE_ABNORMAL,
                    Map.<String, Object>of("result", "empty"));
        }
        return number.longValue();
    }

    private static long second(List<Object> result, long defaultValue) {
        return result != null && result.size() > 1 && result.get(1) instanceof Number number
                ? number.longValue() : defaultValue;
    }
}
