package com.kemall.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 验签配置（与 IAM 共用 kemall.security.jwt 前缀）。
 */
@Data
@ConfigurationProperties(prefix = "kemall.security.jwt")
public class GatewayJwtProperties {

    private String secret;

    private String issuer = "iam";

    private String audience = "kemall-api";
}
