package com.kemall.common.security.http;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * HTTP 入口安全配置（前缀 {@code kemall.security}）。
 */
@Data
@ConfigurationProperties(prefix = "kemall.security")
public class HttpSecurityProperties {

    /** 是否启用公共 JWT 认证过滤器与默认过滤链（签发方自建过滤链时设为 false） */
    private boolean filterEnabled = true;

    /** 是否启用方法级安全 @EnableMethodSecurity */
    private boolean methodSecurityEnabled = true;

    /** 放行白名单（Ant 风格） */
    private List<String> whiteList = new ArrayList<>();
}
