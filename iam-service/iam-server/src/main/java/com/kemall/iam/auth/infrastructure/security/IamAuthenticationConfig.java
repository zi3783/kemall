package com.kemall.iam.auth.infrastructure.security;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;

import java.util.List;

/**
 * IAM 认证配置：仅暴露登录用的 {@link AuthenticationManager}（含账号密码 Provider）。
 * <p>
 * JWT 过滤器、SecurityFilterChain、方法级安全均复用 common-security 公共实现，本类不再配置。
 */
@Configuration
@RequiredArgsConstructor
public class IamAuthenticationConfig {

    private final AccountAuthenticationProvider accountAuthenticationProvider;

    @Bean
    public AuthenticationManager authenticationManager() {
        return new ProviderManager(List.of(accountAuthenticationProvider));
    }
}
