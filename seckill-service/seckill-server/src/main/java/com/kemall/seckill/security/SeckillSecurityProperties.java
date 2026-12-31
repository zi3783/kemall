package com.kemall.seckill.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 秒杀服务安全参数（与网关 / IAM 共用同一套 JWT 密钥与签发方信息）。
 */
@Data
@ConfigurationProperties(prefix = "kemall.security")
public class SeckillSecurityProperties {

    private final Jwt jwt = new Jwt();

    @Data
    public static class Jwt {

        /** Base64 编码的 HMAC 密钥，三个服务必须一致 */
        private String secret;

        private String issuer = "iam";

        private String audience = "kemall-api";
    }
}
