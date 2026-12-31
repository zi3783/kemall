package com.kemall.seckill.security;

import com.kemall.common.contract.jwt.JwtClaimsParser;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 安全相关 Bean 装配（JWT 验签原语复用 common-contract，保证与网关/IAM 同一套算法）。
 */
@Configuration(proxyBeanMethods = false)
public class SeckillSecurityConfig {

    @Bean
    public JwtClaimsParser jwtClaimsParser(SeckillSecurityProperties properties) {
        return new JwtClaimsParser(properties.getJwt().getSecret(),
                properties.getJwt().getIssuer(), properties.getJwt().getAudience());
    }
}
