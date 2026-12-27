package com.kemall.trade.order.infrastructure.redis;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RMap;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;

/**
 * 秒杀 Redis 读取器（trade 消费侧）。
 *
 * <p>Redis 契约（由 seckill-service 写入，变更需两端同步）：</p>
 * <ul>
 *   <li>{@code seckill:req:{requestNo}} String：请求状态 0 处理中 / 1 成功 / 2 失败；
 *       抢购主流程在单个 Lua 内完成「状态=0 → 扣减 → XADD → 状态=1」，因此非 1 一律视为不成功。</li>
 *   <li>{@code seckill:sku:{seckillSkuId}} Hash：秒杀商品快照
 *       activityId/shopId/tenantId/skuId/price/originPrice/currency/startAt/endAt/status，
 *       其中 startAt/endAt 为 epoch 毫秒。</li>
 * </ul>
 *
 * <p>价格以 Redis 为准（不信任 Kafka 消息），避免消息被篡改或携带过期价格。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeckillCatalogReader {

    /** 请求状态键前缀 */
    private static final String REQUEST_KEY_PREFIX = "seckill:req:";

    /** 秒杀商品快照键前缀 */
    private static final String SKU_KEY_PREFIX = "seckill:sku:";

    /** 请求状态：成功（唯一可下单状态） */
    private static final String REQUEST_STATUS_SUCCESS = "1";

    /** 秒杀商品状态：启用 */
    private static final int SKU_STATUS_ENABLED = 1;

    private final RedissonClient redissonClient;

    /**
     * 抢购请求是否已被秒杀服务标记为成功。
     */
    public boolean isRequestSucceeded(String requestNo) {
        Object status = redissonClient.getBucket(REQUEST_KEY_PREFIX + requestNo).get();
        return status != null && REQUEST_STATUS_SUCCESS.equals(String.valueOf(status));
    }

    /**
     * 读取秒杀商品快照；缺失或字段非法返回 empty。
     */
    public Optional<SeckillSkuConfig> findSkuConfig(long seckillSkuId) {
        RMap<String, String> config = redissonClient.getMap(SKU_KEY_PREFIX + seckillSkuId);
        Map<String, String> values = config.readAllMap();
        if (values == null || values.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new SeckillSkuConfig(
                    Long.parseLong(values.get("tenantId")),
                    Long.parseLong(values.get("shopId")),
                    Long.parseLong(values.get("activityId")),
                    Long.parseLong(values.get("skuId")),
                    Long.parseLong(values.get("price")),
                    values.containsKey("originPrice") ? Long.parseLong(values.get("originPrice")) : 0L,
                    values.get("currency"),
                    Instant.ofEpochMilli(Long.parseLong(values.get("startAt"))),
                    Instant.ofEpochMilli(Long.parseLong(values.get("endAt"))),
                    Integer.parseInt(values.get("status"))));
        } catch (RuntimeException e) {
            log.warn("[TRADE][SECKILL] 秒杀商品快照解析失败 seckillSkuId={} values={}", seckillSkuId, values, e);
            return Optional.empty();
        }
    }

    /**
     * 秒杀商品快照（Redis 契约映射）。
     */
    public record SeckillSkuConfig(long tenantId, long shopId, long activityId, long skuId,
                                   long price, long originPrice, String currency,
                                   Instant startAt, Instant endAt, int status) {

        /**
         * 当前是否处于可售窗口。
         */
        public boolean isSelling(LocalDateTime now) {
            if (status != SKU_STATUS_ENABLED) {
                return false;
            }
            long epochMilli = now.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
            return epochMilli >= startAt.toEpochMilli() && epochMilli < endAt.toEpochMilli();
        }
    }
}
