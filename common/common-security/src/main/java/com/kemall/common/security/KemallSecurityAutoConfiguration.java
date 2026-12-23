package com.kemall.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.jwt.JwtClaimsParser;
import com.kemall.common.security.authority.AuthorityLoader;
import com.kemall.common.security.authority.NoopAuthorityLoader;
import com.kemall.common.security.authority.RedisAuthorityLoader;
import com.kemall.common.security.consumer.ConsumerSpaceLoader;
import com.kemall.common.security.consumer.NoopConsumerSpaceLoader;
import com.kemall.common.security.consumer.RedisConsumerSpaceLoader;
import com.kemall.common.security.http.HttpSecurityConfiguration;
import com.kemall.common.security.http.HttpSecurityProperties;
import com.kemall.common.security.install.SecurityContextInstaller;
import com.kemall.common.security.method.MethodSecurityConfiguration;
import com.kemall.common.security.rpc.RpcSecurityConfiguration;
import com.kemall.common.security.rpc.RpcSecurityProperties;
import com.kemall.common.security.token.JwtSecurityProperties;
import com.kemall.common.security.token.JwtTokenVerifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 公共安全自动装配（唯一引导入口）。
 * <p>
 * 结构：context（内核）+ authority（权限加载）+ token（凭据验证）+ install（上下文安装）
 * 为入口无关内核；http / rpc 为两个可独立关闭的入口；method 为方法级安全。
 * <ul>
 *   <li>常驻：JWT 验签原语、权限加载器默认实现、{@link SecurityContextInstaller}</li>
 *   <li>{@code kemall.security.filter-enabled}（默认开）：HTTP 过滤链</li>
 *   <li>{@code kemall.security.rpc.enabled}（默认开，需 classpath 有 Dubbo）：RPC 入口过滤器</li>
 * </ul>
 */
@AutoConfiguration
@EnableConfigurationProperties({JwtSecurityProperties.class, HttpSecurityProperties.class,
        RpcSecurityProperties.class})
@Import({MethodSecurityConfiguration.class, HttpSecurityConfiguration.class, RpcSecurityConfiguration.class})
public class KemallSecurityAutoConfiguration {

    // ===== 常驻：验签原语（签发方也需要，不受开关影响）=====

    @Bean
    @ConditionalOnMissingBean
    public JwtClaimsParser jwtClaimsParser(JwtSecurityProperties properties) {
        return new JwtClaimsParser(properties.getSecret(), properties.getIssuer(), properties.getAudience());
    }

    @Bean
    @ConditionalOnMissingBean
    public JwtTokenVerifier jwtTokenVerifier(JwtClaimsParser parser) {
        return new JwtTokenVerifier(parser);
    }

    // ===== 常驻：权限加载器默认实现（签发方用 @Primary 覆盖）=====

    @Bean
    @ConditionalOnClass(StringRedisTemplate.class)
    @ConditionalOnMissingBean(AuthorityLoader.class)
    public AuthorityLoader redisAuthorityLoader(StringRedisTemplate redisTemplate) {
        return new RedisAuthorityLoader(redisTemplate);
    }

    @Bean
    @ConditionalOnMissingBean(AuthorityLoader.class)
    public AuthorityLoader noopAuthorityLoader() {
        return new NoopAuthorityLoader();
    }

    // ===== 常驻：消费者空间上下文加载器（懒加载时被调用，可被服务覆盖）=====

    @Bean
    @ConditionalOnClass(StringRedisTemplate.class)
    @ConditionalOnMissingBean(ConsumerSpaceLoader.class)
    public ConsumerSpaceLoader redisConsumerSpaceLoader(StringRedisTemplate redisTemplate,
                                                        ObjectMapper objectMapper) {
        return new RedisConsumerSpaceLoader(redisTemplate, objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean(ConsumerSpaceLoader.class)
    public ConsumerSpaceLoader noopConsumerSpaceLoader() {
        return new NoopConsumerSpaceLoader();
    }

    // ===== 常驻：入口无关的上下文安装器 =====

    @Bean
    @ConditionalOnMissingBean
    public SecurityContextInstaller securityContextInstaller(AuthorityLoader authorityLoader,
                                                             ConsumerSpaceLoader consumerSpaceLoader) {
        return new SecurityContextInstaller(authorityLoader, consumerSpaceLoader);
    }
}
