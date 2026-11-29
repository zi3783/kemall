package com.kemall.common.security.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.jwt.JwtClaimsParser;
import com.kemall.common.security.authority.AuthorityLoader;
import com.kemall.common.security.authority.NoopAuthorityLoader;
import com.kemall.common.security.authority.RedisAuthorityLoader;
import com.kemall.common.security.filter.JwtAuthenticationFilter;
import com.kemall.common.security.jwt.JwtSecurityProperties;
import com.kemall.common.security.jwt.JwtTokenVerifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 公共安全自动装配。
 * <p>
 * 常驻：JWT 验签原语 {@link JwtClaimsParser} / {@link JwtTokenVerifier}、权限加载器默认实现。
 * 受 {@code kemall.security.filter-enabled} 控制（默认开）：JWT 过滤器与默认 SecurityFilterChain，
 * 签发方自建过滤链时可关闭。方法级安全由 {@link CommonMethodSecurityConfiguration} 独立控制。
 */
@AutoConfiguration
@EnableConfigurationProperties({JwtSecurityProperties.class, CommonSecurityProperties.class})
@Import(CommonMethodSecurityConfiguration.class)
public class CommonSecurityAutoConfiguration {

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

    // ===== 过滤器与默认过滤链（可关闭）=====

    @Configuration
    @ConditionalOnProperty(prefix = "kemall.security", name = "filter-enabled",
            havingValue = "true", matchIfMissing = true)
    static class FilterConfiguration {

        @Bean
        public JwtAuthenticationFilter jwtAuthenticationFilter(JwtTokenVerifier verifier,
                                                               AuthorityLoader authorityLoader,
                                                               ObjectMapper objectMapper) {
            return new JwtAuthenticationFilter(verifier, authorityLoader, objectMapper);
        }

        /** 仅在 SecurityFilterChain 内生效，避免被容器重复注册。 */
        @Bean
        public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(
                JwtAuthenticationFilter filter) {
            FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
            registration.setEnabled(false);
            return registration;
        }

        @Bean
        public KemallAuthenticationEntryPoint kemallAuthenticationEntryPoint(ObjectMapper objectMapper) {
            return new KemallAuthenticationEntryPoint(objectMapper);
        }

        @Bean
        public KemallAccessDeniedHandler kemallAccessDeniedHandler(ObjectMapper objectMapper) {
            return new KemallAccessDeniedHandler(objectMapper);
        }

        @Bean
        @ConditionalOnMissingBean
        public SecurityFilterChain commonSecurityFilterChain(HttpSecurity http,
                                                             JwtAuthenticationFilter jwtFilter,
                                                             KemallAuthenticationEntryPoint entryPoint,
                                                             KemallAccessDeniedHandler accessDeniedHandler,
                                                             CommonSecurityProperties properties) throws Exception {
            http.csrf(csrf -> csrf.disable())
                    .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .headers(h -> h.frameOptions(frame -> frame.sameOrigin()))
                    .authorizeHttpRequests(auth -> {
                        for (String path : properties.getWhiteList()) {
                            auth.requestMatchers(path).permitAll();
                        }
                        auth.requestMatchers(HttpMethod.OPTIONS).permitAll()
                                .anyRequest().authenticated();
                    })
                    .exceptionHandling(e -> e
                            .authenticationEntryPoint(entryPoint)
                            .accessDeniedHandler(accessDeniedHandler))
                    .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
            return http.build();
        }
    }
}
