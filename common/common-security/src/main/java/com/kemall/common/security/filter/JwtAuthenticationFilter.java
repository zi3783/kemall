package com.kemall.common.security.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.constant.HeaderNames;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.auth.KemallAuthentication;
import com.kemall.common.security.auth.LazyAuthoritySet;
import com.kemall.common.security.authority.AuthorityLoader;
import com.kemall.common.security.jwt.JwtTokenVerifier;
import com.kemall.common.security.model.LoginUser;
import com.kemall.common.security.model.UserContext;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 微服务第二重 JWT 认证过滤器（运行于 SecurityFilterChain 内）。
 * <p>
 * 职责：验签 → 交叉校验 X-User-Id 头 → 写入 SecurityContext（懒加载权限）与 UserContext。
 * 不做会话撤销校验（由网关负责）；权限集合仅在 @PreAuthorize 评估时触发加载。
 */
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenVerifier jwtTokenVerifier;
    private final AuthorityLoader authorityLoader;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(JwtTokenVerifier jwtTokenVerifier,
                                   AuthorityLoader authorityLoader,
                                   ObjectMapper objectMapper) {
        this.jwtTokenVerifier = jwtTokenVerifier;
        this.authorityLoader = authorityLoader;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String authorization = request.getHeader("Authorization");
        if (StringUtils.hasText(authorization) && authorization.startsWith("Bearer ")) {
            String token = authorization.substring(7);
            try {
                LoginUser user = jwtTokenVerifier.verifyAccessToken(token);

                String headerUserId = request.getHeader(HeaderNames.USER_ID);
                if (StringUtils.hasText(headerUserId)
                        && !headerUserId.equals(String.valueOf(user.getUserId()))) {
                    log.warn("[SEC] 网关头与 token 用户不一致 headerUserId={} tokenUserId={}",
                            headerUserId, user.getUserId());
                    writeUnauthorized(response);
                    return;
                }

                KemallAuthentication authentication =
                        new KemallAuthentication(user, new LazyAuthoritySet(authorityLoader, user));
                SecurityContextHolder.getContext().setAuthentication(authentication);
                UserContext.set(user);
            } catch (BusinessException | JwtException | IllegalArgumentException e) {
                log.warn("[SEC] 第二重 JWT 认证失败: {}", e.getMessage());
                writeUnauthorized(response);
                return;
            }
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
            UserContext.clear();
        }
    }

    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(ErrorCodes.UNAUTHORIZED)));
    }
}
