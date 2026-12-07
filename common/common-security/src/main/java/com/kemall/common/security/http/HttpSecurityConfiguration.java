package com.kemall.common.security.http;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * HTTP 入口装配：JWT 认证过滤器、401/403 处理器与默认 SecurityFilterChain。
 * <p>
 * 可通过 {@code kemall.security.filter-enabled=false} 整体关闭（签发方自建过滤链时）。
 */
@Configuration
@ConditionalOnProperty(prefix = "kemall.security", name = "filter-enabled",
        havingValue = "true", matchIfMissing = true)
public class HttpSecurityConfiguration {

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(com.kemall.common.security.token.JwtTokenVerifier verifier,
                                                           com.kemall.common.security.install.SecurityContextInstaller installer,
                                                           ObjectMapper objectMapper) {
        return new JwtAuthenticationFilter(verifier, installer, objectMapper);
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
                                                         HttpSecurityProperties properties) throws Exception {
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
