package com.kemall.seckill.config;

import org.redisson.Redisson;
import org.redisson.api.RScriptReactive;
import org.redisson.api.RedissonClient;
import org.redisson.api.RedissonReactiveClient;
import org.redisson.client.codec.StringCodec;
import org.redisson.config.Config;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Redisson 显式装配。
 *
 * <p>不引 {@code redisson-spring-boot-starter}：其 Spring Data 适配层面向 Spring Data Redis 4.x，
 * 与本项目的 Spring Boot 3.5 不兼容。这里用核心 {@link RedissonClient} 手工构建，WebFlux 下只用响应式视图。</p>
 *
 * <p>编码约定（与 {@code SeckillRedisKeys} 保持一致）：业务默认沿用 Redisson 默认 codec，
 * 供 trade 侧读取 {@code seckill:req:*} / {@code seckill:sku:*}；Lua 脚本与库存/限购/凭证类 Key
 * 一律走 {@link StringCodec}（{@link #seckillScript}），保证脚本、redis-cli、核账脚本可直接读写。</p>
 */
@Configuration(proxyBeanMethods = false)
public class SeckillRedisConfig {

    @Bean(destroyMethod = "shutdown")
    public RedissonClient seckillRedissonClient(SeckillRedisProperties properties) {
        Config config = new Config();
        List<String> nodes = properties.getClusterNodes();
        if (nodes != null && !nodes.isEmpty()) {
            String[] addresses = nodes.stream()
                    .map(node -> node.contains("://") ? node : "redis://" + node)
                    .toArray(String[]::new);
            config.useClusterServers()
                    .addNodeAddress(addresses)
                    .setPassword(properties.getPassword())
                    .setTimeout((int) properties.getTimeoutMillis());
        } else {
            config.useSingleServer()
                    .setAddress("redis://" + properties.getHost() + ":" + properties.getPort())
                    .setDatabase(properties.getDatabase())
                    .setPassword(properties.getPassword())
                    .setTimeout((int) properties.getTimeoutMillis());
        }
        return Redisson.create(config);
    }

    @Bean
    public RedissonReactiveClient seckillRedissonReactiveClient(RedissonClient redissonClient) {
        return redissonClient.reactive();
    }

    /**
     * 纯文本 Lua 执行器：KEYS / ARGV 均按 UTF-8 字符串下发，脚本内可直接 tonumber。
     */
    @Bean
    public RScriptReactive seckillScript(RedissonReactiveClient reactiveClient) {
        return reactiveClient.getScript(StringCodec.INSTANCE);
    }
}
