package com.kemall.seckill.security;

import com.kemall.common.contract.constant.HeaderNames;
import com.kemall.common.contract.constant.TokenClaimNames;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.jwt.JwtClaims;
import com.kemall.common.contract.jwt.JwtClaimsParser;
import com.kemall.seckill.error.SeckillBusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * 第二重 JWT 认证（WebFlux 版，替代 common-security 的 Servlet 过滤器）。
 *
 * <p>只做验签 + 用途校验 + 网关头交叉校验，并把主体写入 Reactor Context；
 * 是否必须登录由具体 Handler 通过 {@link SeckillPrincipalContext#required()} 决定，
 * 权限码校验由 {@link SeckillAccessGuard} 按需触发（懒加载，不过度读 Redis）。</p>
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class SeckillJwtWebFilter implements WebFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtClaimsParser jwtClaimsParser;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String authorization = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            return chain.filter(exchange);
        }
        JwtClaims claims;
        try {
            claims = jwtClaimsParser.parse(authorization.substring(BEARER_PREFIX.length()).trim());
        } catch (RuntimeException e) {
            log.warn("[SECKILL][SEC] token 验签失败 path={} msg={}", exchange.getRequest().getPath(), e.getMessage());
            return Mono.error(new SeckillBusinessException(ErrorCodes.UNAUTHORIZED));
        }
        if (!TokenClaimNames.PURPOSE_ACCESS.equals(claims.getTokenPurpose()) || claims.getUserId() == null) {
            log.warn("[SECKILL][SEC] token 用途或主体非法 path={}", exchange.getRequest().getPath());
            return Mono.error(new SeckillBusinessException(ErrorCodes.UNAUTHORIZED));
        }
        SeckillPrincipal principal = new SeckillPrincipal(claims.getUserId(), claims.getSessionId(),
                claims.getTenantId(), claims.getShopId(), claims.getMemberId(),
                claims.getPlatformMemberId(), authorization.substring(BEARER_PREFIX.length()).trim());
        return chain.filter(exchange)
                .contextWrite(context -> SeckillPrincipalContext.put(context, principal));
    }
}
