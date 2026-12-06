package com.kemall.common.security.auth;

import com.kemall.common.security.model.LoginUser;

import java.util.Collection;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

/**
 * 已认证登录主体：principal 为 {@link LoginUser}，authorities 为 {@link LazyAuthoritySet}（懒加载）。
 * <p>
 * 过滤器验签通过后构造，标记为已认证；{@code anyRequest().authenticated()} 即放行，
 * 权限集合仅在 {@code @PreAuthorize} 评估时触发加载。
 */
public class KemallAuthentication extends AbstractAuthenticationToken {

    private static final long serialVersionUID = 1L;

    private final LoginUser principal;

    private final Collection<GrantedAuthority> authorities;

    public KemallAuthentication(LoginUser principal, LazyAuthoritySet authorities) {
        super(null);
        this.authorities = authorities;
        this.principal = principal;
        setAuthenticated(true);
    }

    @Override
    public Object getPrincipal() {
        return principal;
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    public LoginUser getLoginUser() {
        return principal;
    }

    @Override
    public Collection<GrantedAuthority> getAuthorities() {
        return this.authorities;
    }
}
