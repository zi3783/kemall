package com.kemall.common.security.context;

import com.kemall.common.security.authority.LazyAuthoritySet;

import java.util.Collection;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

/**
 * 已认证登录主体：principal 为 {@link LoginUser}，authorities 为 {@link LazyAuthoritySet}（懒加载）。
 * <p>
 * 由各入口（HTTP 过滤器 / Dubbo Provider 过滤器）经 {@code SecurityContextInstaller} 构造；
 * {@code credentials} 携带原始 accessToken，供下游 RPC 调用时透传（{@code KemallRpcHeaders.ACCESS_TOKEN}）。
 * {@code anyRequest().authenticated()} 即放行，权限集合仅在 {@code @PreAuthorize} 评估时触发加载。
 */
public class KemallAuthentication extends AbstractAuthenticationToken {

    private static final long serialVersionUID = 1L;

    private final LoginUser principal;

    /** 原始 accessToken，供 RPC 链路透传；无凭据来源时为 null */
    private final String rawToken;

    private final Collection<GrantedAuthority> authorities;

    public KemallAuthentication(LoginUser principal, LazyAuthoritySet authorities, String rawToken) {
        super(null);
        this.authorities = authorities;
        this.principal = principal;
        this.rawToken = rawToken;
        setAuthenticated(true);
    }

    @Override
    public Object getPrincipal() {
        return principal;
    }

    @Override
    public Object getCredentials() {
        return rawToken;
    }

    public LoginUser getLoginUser() {
        return principal;
    }

    @Override
    public Collection<GrantedAuthority> getAuthorities() {
        return this.authorities;
    }
}
