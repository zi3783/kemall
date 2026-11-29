package com.kemall.gateway.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.constant.IamSessionKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * IAM 会话校验：会话被撤销或过期时立即拒绝。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SessionValidationService {

    private final ReactiveStringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public Mono<Boolean> isActive(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return Mono.just(false);
        }
        return redisTemplate.opsForValue()
                .get(IamSessionKeys.sessionKey(sessionId))
                .map(this::isActiveJson)
                .defaultIfEmpty(false)
                .onErrorResume(e -> {
                    log.error("[GATEWAY] 会话校验失败 sessionId={}", sessionId, e);
                    return Mono.just(false);
                });
    }

    private boolean isActiveJson(String json) {
        try {
            JsonNode node = objectMapper.readTree(json);
            return !node.path("revoked").asBoolean(false);
        } catch (Exception e) {
            log.warn("[GATEWAY] 会话 JSON 解析失败", e);
            return false;
        }
    }
}
