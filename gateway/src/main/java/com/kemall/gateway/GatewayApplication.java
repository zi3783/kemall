package com.kemall.gateway;

import com.kemall.gateway.config.GatewayJwtProperties;
import com.kemall.gateway.config.GatewaySecurityProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * 统一网关：第一重 JWT 认证 + Redis 会话校验 + 上下文注入。
 */
@SpringBootApplication
@EnableConfigurationProperties({GatewayJwtProperties.class, GatewaySecurityProperties.class})
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
