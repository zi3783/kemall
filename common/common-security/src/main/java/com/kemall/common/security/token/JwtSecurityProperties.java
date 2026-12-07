package com.kemall.common.security.token;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 配置：签发方与验签方共用。
 */
@Data
@ConfigurationProperties(prefix = "kemall.security.jwt")
public class JwtSecurityProperties {

    private String secret;

    private String issuer = "iam";

    private String audience = "kemall-api";

    /** Access Token 有效期（秒） */
    private long accessExpiration = 1800;

    /** Refresh Token 有效期（秒） */
    private long refreshExpiration = 604800;
}
