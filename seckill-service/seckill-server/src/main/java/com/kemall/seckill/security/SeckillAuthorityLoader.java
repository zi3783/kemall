package com.kemall.seckill.security;

import com.kemall.common.contract.constant.PermissionCacheKeys;
import com.kemall.common.contract.support.PermissionCacheKeyBuilder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonReactiveClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 权限编码加载器（响应式只读，与 IAM 共用 {@code iam:perm:*} Key 契约）。
 *
 * <p>Key 由 IAM 用 StringRedisTemplate 写入（纯字符串 CSV），因此这里统一用 {@link StringCodec} 读取。
 * Redis 异常时 fail-close（返回空权限集），与 common-security 的 Servlet 版语义一致。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeckillAuthorityLoader {

    private final RedissonReactiveClient redissonReactiveClient;

    public Mono<Set<String>> load(SeckillPrincipal principal) {
        if (principal == null || principal.sessionId() == null || principal.sessionId().isBlank()) {
            return Mono.just(Set.of());
        }
        String cacheKey = PermissionCacheKeyBuilder.cacheKey(principal.sessionId(), principal.tenantId(),
                principal.shopId(), principal.memberId(), principal.platformMemberId());
        return redissonReactiveClient.<String>getBucket(PermissionCacheKeys.VERSION_KEY, StringCodec.INSTANCE).get()
                .defaultIfEmpty(PermissionCacheKeys.DEFAULT_VERSION)
                .flatMap(version -> redissonReactiveClient
                        .<String>getBucket(PermissionCacheKeyBuilder.entryKey(version, cacheKey), StringCodec.INSTANCE).get())
                .map(SeckillAuthorityLoader::parse)
                .defaultIfEmpty(Set.of())
                .onErrorResume(e -> {
                    log.warn("[SECKILL][SEC] 加载权限失败 sessionId={}，降级为空权限: {}",
                            principal.sessionId(), e.getMessage());
                    return Mono.just(Set.of());
                });
    }

    private static Set<String> parse(String raw) {
        if (raw == null || raw.isBlank() || PermissionCacheKeys.EMPTY_MARK.equals(raw)) {
            return Set.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(code -> !code.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
