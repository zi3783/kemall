package com.kemall.common.security.authority;

import com.kemall.common.contract.constant.PermissionCacheKeys;
import com.kemall.common.contract.support.PermissionCacheKeyBuilder;
import com.kemall.common.security.context.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 默认权限加载器：从共享 Redis 读取权限编码集合（只读，不回源）。
 * <p>
 * 与签发方共用同一套 key 契约（{@link PermissionCacheKeys} / {@link PermissionCacheKeyBuilder}），
 * 通过全局版本号感知缓存失效。Redis miss 或异常时返回空集（fail-close）。
 */
@Slf4j
@RequiredArgsConstructor
public class RedisAuthorityLoader implements AuthorityLoader {

    private final StringRedisTemplate redisTemplate;

    @Override
    public Set<String> loadAuthorities(LoginUser user) {
        if (user == null || user.getSessionId() == null || user.getSessionId().isBlank()) {
            return Set.of();
        }
        try {
            String cacheKey = PermissionCacheKeyBuilder.cacheKey(
                    user.getSessionId(), user.getTenantId(), user.getShopId(),
                    user.getMemberId(), user.getPlatformMemberId());
            String version = redisTemplate.opsForValue().get(PermissionCacheKeys.VERSION_KEY);
            if (version == null) {
                version = PermissionCacheKeys.DEFAULT_VERSION;
            }
            String raw = redisTemplate.opsForValue().get(PermissionCacheKeyBuilder.entryKey(version, cacheKey));
            if (raw == null) {
                return Set.of();
            }
            if (PermissionCacheKeys.EMPTY_MARK.equals(raw) || raw.isBlank()) {
                return Set.of();
            }
            return Arrays.stream(raw.split(","))
                    .filter(code -> code != null && !code.isBlank())
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        } catch (Exception e) {
            log.warn("[SEC] 从 Redis 加载权限失败 sessionId={}，降级为空权限: {}",
                    user.getSessionId(), e.getMessage());
            return Set.of();
        }
    }
}
