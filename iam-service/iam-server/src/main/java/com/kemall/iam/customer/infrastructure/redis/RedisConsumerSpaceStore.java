package com.kemall.iam.customer.infrastructure.redis;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.consumer.ConsumerSpaceContext;
import com.kemall.common.contract.constant.IamSessionKeys;
import com.kemall.iam.customer.application.port.ConsumerSpaceStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 基于 Redis 的消费者空间上下文存储实现。
 * <p>
 * key：{@code iam:consumer:space:{sessionId}}，String(JSON)，TTL 由写入方传入
 * （当前为 refresh 有效期）。会话撤销/过期后 key 可能短暂残留，由 TTL 自然过期，
 * 语义上的不可用由读取方校验会话保证。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RedisConsumerSpaceStore implements ConsumerSpaceStore {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Override
    public void save(ConsumerSpaceContext context, Duration ttl) {
        try {
            String json = objectMapper.writeValueAsString(context);
            redisTemplate.opsForValue().set(key(context.getSessionId()), json, ttl);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("消费者空间上下文序列化失败", e);
        }
    }

    @Override
    public ConsumerSpaceContext get(String sessionId) {
        String json = redisTemplate.opsForValue().get(key(sessionId));
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readValue(json, ConsumerSpaceContext.class);
        } catch (JsonProcessingException e) {
            log.error("读取消费者空间上下文反序列化失败 sessionId={}", sessionId, e);
            return null;
        }
    }

    @Override
    public void delete(String sessionId) {
        redisTemplate.delete(key(sessionId));
    }

    private String key(String sessionId) {
        return IamSessionKeys.consumerSpaceKey(sessionId);
    }
}
