package com.kemall.seckill.infrastructure.redis;

import com.kemall.seckill.config.SeckillProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * 秒杀 Redis Key 存活时间计算（技术策略，仅供 Redis 适配器使用）。
 *
 * <p>活动结束后仍需保留一个核账窗口（{@code seckill.retention-days}），
 * 因此活动维度 Key 的 TTL 按「结束时间 + 保留天数」计算，且不短于 1 小时。</p>
 */
@Component
@RequiredArgsConstructor
public class SeckillKeyTtl {

    private static final long MIN_TTL_SECONDS = 3600L;

    private final SeckillProperties properties;

    public Duration forActivityEnd(Instant endAt) {
        return Duration.ofSeconds(secondsForActivityEnd(endAt));
    }

    public long secondsForActivityEnd(Instant endAt) {
        long seconds = endAt.plus(Duration.ofDays(properties.getRetentionDays())).getEpochSecond()
                - Instant.now().getEpochSecond();
        return Math.max(seconds, MIN_TTL_SECONDS);
    }
}
