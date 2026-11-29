package com.kemall.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.constant.HeaderNames;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.jwt.JwtClaims;
import com.kemall.common.contract.result.Result;
import com.kemall.gateway.config.GatewaySecurityProperties;
import com.kemall.gateway.security.GatewayJwtVerifier;
import com.kemall.gateway.security.SessionValidationService;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

/**
 * 第一重认证过滤器：验签 + Redis 会话校验 + 上下文头注入。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    private final GatewayJwtVerifier jwtVerifier;
    private final SessionValidationService sessionValidationService;
    private final GatewaySecurityProperties securityProperties;
    private final ObjectMapper objectMapper;

    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        // 1. 永远剥离客户端伪造的内部头
        ServerHttpRequest stripped = exchange.getRequest().mutate()
                .headers(this::stripInternalHeaders)
                .build();
        final ServerWebExchange sanitizedExchange = exchange.mutate().request(stripped).build();

        String path = sanitizedExchange.getRequest().getURI().getPath();
        if (isWhiteListed(path)) {
            return chain.filter(sanitizedExchange);
        }

        String authorization = sanitizedExchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (!StringUtils.hasText(authorization) || !authorization.startsWith("Bearer ")) {
            return unauthorized(sanitizedExchange);
        }

        JwtClaims claims;
        try {
            claims = jwtVerifier.verifyAccessToken(authorization.substring(7));
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("[GATEWAY] JWT 验签失败 path={} reason={}", path, e.getMessage());
            return unauthorized(sanitizedExchange);
        }

        String sessionId = claims.getSessionId();
        return sessionValidationService.isActive(sessionId).flatMap(active -> {
            if (!active) {
                return unauthorized(sanitizedExchange);
            }
            ServerHttpRequest mutated = sanitizedExchange.getRequest().mutate()
                    .headers(headers -> injectContext(headers, claims, sessionId))
                    .build();
            return chain.filter(sanitizedExchange.mutate().request(mutated).build());
        });
    }

    private void stripInternalHeaders(HttpHeaders headers) {
        headers.remove(HeaderNames.USER_ID);
        headers.remove(HeaderNames.SESSION_ID);
        headers.remove(HeaderNames.TENANT_ID);
        headers.remove(HeaderNames.SHOP_ID);
        headers.remove(HeaderNames.MEMBER_ID);
        headers.remove(HeaderNames.PLATFORM_MEMBER_ID);
    }

    private void injectContext(HttpHeaders headers, JwtClaims claims, String sessionId) {
        headers.set(HeaderNames.USER_ID, String.valueOf(claims.getUserId()));
        headers.set(HeaderNames.SESSION_ID, sessionId);
        setClaim(headers, HeaderNames.TENANT_ID, claims.getTenantId());
        setClaim(headers, HeaderNames.SHOP_ID, claims.getShopId());
        setClaim(headers, HeaderNames.MEMBER_ID, claims.getMemberId());
        setClaim(headers, HeaderNames.PLATFORM_MEMBER_ID, claims.getPlatformMemberId());
    }

    private void setClaim(HttpHeaders headers, String headerName, Object value) {
        if (value != null) {
            headers.set(headerName, String.valueOf(value));
        }
    }

    private boolean isWhiteListed(String path) {
        return securityProperties.getWhiteList().stream().anyMatch(pattern -> pathMatcher.match(pattern, path));
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        try {
            byte[] bytes = objectMapper.writeValueAsString(Result.fail(ErrorCodes.UNAUTHORIZED))
                    .getBytes(StandardCharsets.UTF_8);
            DataBuffer buffer = response.bufferFactory().wrap(bytes);
            return response.writeWith(Mono.just(buffer));
        } catch (Exception e) {
            return response.setComplete();
        }
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 100;
    }
}
