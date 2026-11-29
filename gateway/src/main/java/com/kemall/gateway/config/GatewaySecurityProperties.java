package com.kemall.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 网关安全配置。
 */
@Data
@ConfigurationProperties(prefix = "kemall.gateway")
public class GatewaySecurityProperties {

    private List<String> whiteList = new ArrayList<>();
}
