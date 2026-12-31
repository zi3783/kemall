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
import jakarta.annotation.PostConstruct;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 第一重认证过滤器：验签 + Redis 会话校验 + 上下文头注入。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    /** 白名单匹配结果缓存上限：超过即清空，防止随机路径把缓存撑大。 */
    private static final int WHITE_LIST_CACHE_LIMIT = 1024;

    private final GatewayJwtVerifier jwtVerifier;
    private final SessionValidationService sessionValidationService;
    private final GatewaySecurityProperties securityProperties;
    private final ObjectMapper objectMapper;

    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    private final Map<String, Boolean> whiteListCache = new ConcurrentHashMap<>();

    /** 白名单全量模式（启动后不变），Ant 匹配语义与配置完全一致。 */
    private List<String> whiteListPatterns = List.of();

    /** 不含通配符的白名单模式，命中即必然匹配，作为 O(1) 快路径。 */
    private Set<String> exactPatterns = Set.of();

    /** 401 响应体固定，启动期预编码一次复用。 */
    private byte[] unauthorizedBody;

    @PostConstruct
    void init() {
        this.whiteListPatterns = Collections.unmodifiableList(new ArrayList<>(securityProperties.getWhiteList()));
        Set<String> exact = new HashSet<>();
        for (String pattern : whiteListPatterns) {
            if (pattern != null && !isWildcard(pattern)) {
                exact.add(pattern);
            }
        }
        this.exactPatterns = Set.copyOf(exact);
        this.unauthorizedBody = encodeUnauthorizedBody();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (isWhiteListed(path)) {
            return chain.filter(withStrippedHeaders(exchange));
        }

        String authorization = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (!StringUtils.hasText(authorization) || !authorization.startsWith("Bearer ")) {
            return unauthorized(exchange);
        }

        JwtClaims claims;
        try {
            claims = jwtVerifier.verifyAccessToken(authorization.substring(7));
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("[GATEWAY] JWT 验签失败 path={} reason={}", path, e.getMessage());
            return unauthorized(exchange);
        }

        String sessionId = claims.getSessionId();
        return sessionValidationService.isActive(sessionId).flatMap(active -> {
            if (!active) {
                return unauthorized(exchange);
            }
            // 剥离伪造内部头与注入上下文头合并为一次重建，先移除再覆盖，语义与分两次重建一致
            ServerHttpRequest mutated = exchange.getRequest().mutate()
                    .headers(headers -> {
                        stripInternalHeaders(headers);
                        injectContext(headers, claims, sessionId);
                    })
                    .build();
            return chain.filter(exchange.mutate().request(mutated).build());
        });
    }

    /**
     * 白名单判定：精确模式直接命中；其余走 Ant 匹配并按 path 缓存结果（模式集合启动后不变）。
     */
    private boolean isWhiteListed(String path) {
        if (exactPatterns.contains(path)) {
            return true;
        }
        Boolean cached = whiteListCache.get(path);
        if (cached != null) {
            return cached;
        }
        boolean matched = whiteListPatterns.stream().anyMatch(pattern -> pathMatcher.match(pattern, path));
        if (whiteListCache.size() >= WHITE_LIST_CACHE_LIMIT) {
            whiteListCache.clear();
        }
        whiteListCache.put(path, matched);
        return matched;
    }

    private boolean isWildcard(String pattern) {
        return pattern.indexOf('*') >= 0 || pattern.indexOf('?') >= 0 || pattern.indexOf('{') >= 0;
    }

    private ServerWebExchange withStrippedHeaders(ServerWebExchange exchange) {
        ServerHttpRequest stripped = exchange.getRequest().mutate()
                .headers(this::stripInternalHeaders)
                .build();
        return exchange.mutate().request(stripped).build();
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

    private Mono<Void> unauthorized(ServerWebExchange exchange) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] body = this.unauthorizedBody;
        if (body == null) {
            return response.setComplete();
        }
        DataBuffer buffer = response.bufferFactory().wrap(body);
        return response.writeWith(Mono.just(buffer));
    }

    private byte[] encodeUnauthorizedBody() {
        try {
            return objectMapper.writeValueAsString(Result.fail(ErrorCodes.UNAUTHORIZED))
                    .getBytes(StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.error("[GATEWAY] 401 响应体预编码失败", e);
            return null;
        }
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 100;
    }
}
