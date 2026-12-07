package com.kemall.common.security.http;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kemall.common.contract.constant.HeaderNames;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.result.Result;
import com.kemall.common.security.install.SecurityContextInstaller;
import com.kemall.common.security.token.JwtTokenVerifier;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 微服务第二重 JWT 认证过滤器（运行于 SecurityFilterChain 内，HTTP 入口）。
 * <p>
 * 职责：验签 → 交叉校验 X-User-Id 头 → 经 {@link SecurityContextInstaller} 安装上下文。
 * credentials 携带原始 accessToken，供 Dubbo Consumer 过滤器向下游透传。
 * 不做会话撤销校验（由网关负责）；权限集合仅在 @PreAuthorize 评估时触发加载。
 */
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenVerifier jwtTokenVerifier;
    private final SecurityContextInstaller securityContextInstaller;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(JwtTokenVerifier jwtTokenVerifier,
                                   SecurityContextInstaller securityContextInstaller,
                                   ObjectMapper objectMapper) {
        this.jwtTokenVerifier = jwtTokenVerifier;
        this.securityContextInstaller = securityContextInstaller;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String authorization = request.getHeader("Authorization");
        if (StringUtils.hasText(authorization) && authorization.startsWith("Bearer ")) {
            String token = authorization.substring(7);
            try {
                var user = jwtTokenVerifier.verifyAccessToken(token);

                String headerUserId = request.getHeader(HeaderNames.USER_ID);
                if (StringUtils.hasText(headerUserId)
                        && !headerUserId.equals(String.valueOf(user.getUserId()))) {
                    log.warn("[SEC] 网关头与 token 用户不一致 headerUserId={} tokenUserId={}",
                            headerUserId, user.getUserId());
                    writeUnauthorized(response);
                    return;
                }

                securityContextInstaller.install(user, token);
            } catch (BusinessException | JwtException | IllegalArgumentException e) {
                log.warn("[SEC] 第二重 JWT 认证失败: {}", e.getMessage());
                writeUnauthorized(response);
                return;
            }
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            securityContextInstaller.clear();
        }
    }

    private void writeUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(ErrorCodes.UNAUTHORIZED)));
    }
}
