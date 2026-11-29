package com.kemall.common.security.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/** 方法级安全开关：默认开启，可通过 kemall.security.method-security.enabled=false 关闭。 */
@Configuration
@EnableMethodSecurity
@ConditionalOnProperty(prefix = "kemall.security", name = "method-security.enabled",
        havingValue = "true", matchIfMissing = true)
public class CommonMethodSecurityConfiguration {
}
