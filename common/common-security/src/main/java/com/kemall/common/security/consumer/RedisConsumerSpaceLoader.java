package com.kemall.common.security.consumer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.constant.IamSessionKeys;
import com.kemall.common.contract.consumer.ConsumerSpaceContext;
import com.kemall.common.security.context.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 默认消费者空间上下文加载器：从共享 Redis 读取（只读，不回源）。
 * <p>
 * key 契约见 {@link IamSessionKeys}：
 * <ol>
 *   <li>{@code iam:session:{sessionId}} —— 会话主体；不存在或 {@code revoked=true} 即上下文不可用</li>
 *   <li>{@code iam:consumer:space:{sessionId}} —— 消费者空间上下文 JSON</li>
 * </ol>
 * 会话过期由 key TTL 保证（过期后 key 不存在）；任意异常返回 null（fail-close）。
 */
@Slf4j
@RequiredArgsConstructor
public class RedisConsumerSpaceLoader implements ConsumerSpaceLoader {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Override
    public ConsumerSpaceContext load(LoginUser user) {
        if (user == null || user.getSessionId() == null || user.getSessionId().isBlank()) {
            return null;
        }
        String sessionId = user.getSessionId();
        try {
            if (!isSessionActive(sessionId)) {
                return null;
            }
            String json = redisTemplate.opsForValue().get(IamSessionKeys.consumerSpaceKey(sessionId));
            if (json == null) {
                return null;
            }
            ConsumerSpaceContext context = objectMapper.readValue(json, ConsumerSpaceContext.class);
            if (context.getUserId() != null && !context.getUserId().equals(user.getUserId())) {
                log.warn("[SEC] 消费者空间上下文与登录用户不匹配，忽略 sessionId={}", sessionId);
                return null;
            }
            return context;
        } catch (Exception e) {
            log.warn("[SEC] 从 Redis 加载消费者空间上下文失败 sessionId={}，降级为无上下文: {}",
                    sessionId, e.getMessage());
            return null;
        }
    }

    private boolean isSessionActive(String sessionId) throws JsonProcessingException {
        String json = redisTemplate.opsForValue().get(IamSessionKeys.sessionKey(sessionId));
        if (json == null) {
            return false;
        }
        JsonNode node = objectMapper.readTree(json);
        return !node.path("revoked").asBoolean(false);
    }
}
