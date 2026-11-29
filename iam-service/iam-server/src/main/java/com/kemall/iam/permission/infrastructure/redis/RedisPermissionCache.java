package com.kemall.iam.permission.infrastructure.redis;

import com.kemall.common.contract.constant.PermissionCacheKeys;
import com.kemall.common.contract.support.PermissionCacheKeyBuilder;
import com.kemall.iam.permission.application.port.PermissionCache;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 基于 Redis 的权限缓存实现，key 契约复用公共 {@link PermissionCacheKeys} / {@link PermissionCacheKeyBuilder}，
 * 与各服务读取方保持一致，避免漂移。
 */
@Component
@RequiredArgsConstructor
public class RedisPermissionCache implements PermissionCache {

    private final StringRedisTemplate redisTemplate;

    @Override
    public Optional<Set<String>> get(String cacheKey) {
        String raw = redisTemplate.opsForValue().get(PermissionCacheKeyBuilder.entryKey(currentVersion(), cacheKey));
        if (raw == null) {
            return Optional.empty();
        }
        if (PermissionCacheKeys.EMPTY_MARK.equals(raw) || raw.isBlank()) {
            return Optional.of(Set.of());
        }
        return Optional.of(Arrays.stream(raw.split(","))
                .filter(code -> !code.isBlank())
                .collect(Collectors.toCollection(LinkedHashSet::new)));
    }

    @Override
    public void put(String cacheKey, Set<String> authorities, long ttlSeconds) {
        String value = authorities == null || authorities.isEmpty()
                ? PermissionCacheKeys.EMPTY_MARK
                : String.join(",", authorities);
        redisTemplate.opsForValue().set(PermissionCacheKeyBuilder.entryKey(currentVersion(), cacheKey),
                value, Duration.ofSeconds(ttlSeconds));
    }

    @Override
    public void evict(String cacheKey) {
        redisTemplate.delete(PermissionCacheKeyBuilder.entryKey(currentVersion(), cacheKey));
    }

    @Override
    public void invalidateAll() {
        redisTemplate.opsForValue().increment(PermissionCacheKeys.VERSION_KEY);
    }

    private String currentVersion() {
        String version = redisTemplate.opsForValue().get(PermissionCacheKeys.VERSION_KEY);
        return version == null ? PermissionCacheKeys.DEFAULT_VERSION : version;
    }
}
