package com.kemall.seckill.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 秒杀服务 Redis 连接参数（独立于 {@code spring.data.redis}，因为本服务不使用 Spring Data Redis）。
 *
 * <p>生产必须使用 Cluster：库存桶与限购槽的 Hash Tag 只有在 Cluster 下才有意义。
 * {@code cluster-nodes} 非空即启用集群模式，否则退化单机（仅本地开发）。</p>
 */
@Data
@ConfigurationProperties(prefix = "seckill.redis")
public class SeckillRedisProperties {

    private String host = "127.0.0.1";

    private int port = 6379;

    private int database = 0;

    private String password;

    /** 集群节点，例如 10.0.0.1:7000；非空即启用 Cluster */
    private List<String> clusterNodes = new ArrayList<>();

    /** 命令超时（毫秒） */
    private long timeoutMillis = 3000L;
}
