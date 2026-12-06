package com.kemall.common.security.auth;

import com.kemall.common.security.authority.AuthorityLoader;
import com.kemall.common.security.model.LoginUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.AbstractSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 懒加载权限集合：仅在首次被访问（{@code iterator()}/{@code size()}）时，
 * 触发 {@link AuthorityLoader} 从数据源加载，并缓存到当前请求结束。
 * <p>
 * 这样未标注 {@code @PreAuthorize} 的接口不会付出权限加载成本；
 * 同一请求内多次鉴权只加载一次。加载失败降级为空集（fail-close）。
 */
@Slf4j
public class LazyAuthoritySet extends AbstractSet<GrantedAuthority> {

    private final AuthorityLoader authorityLoader;
    private final LoginUser user;

    private volatile Set<GrantedAuthority> delegate;
    private volatile boolean loaded;

    public LazyAuthoritySet(AuthorityLoader authorityLoader, LoginUser user) {
        this.authorityLoader = authorityLoader;
        this.user = user;
    }

    @Override
    public Iterator<GrantedAuthority> iterator() {
        return ensureLoaded().iterator();
    }

    @Override
    public int size() {
        return ensureLoaded().size();
    }

    private Set<GrantedAuthority> ensureLoaded() {
        if (loaded) {
            return delegate;
        }
        synchronized (this) {
            if (loaded) {
                return delegate;
            }
            Set<GrantedAuthority> resolved = new LinkedHashSet<>();
            try {
                Set<String> codes = authorityLoader.loadAuthorities(user);
                if (codes != null) {
                    for (String code : codes) {
                        if (code != null && !code.isBlank()) {
                            resolved.add(new SimpleGrantedAuthority(code));
                        }
                    }
                }
            } catch (Exception e) {
                log.warn("[SEC] 懒加载权限异常 sessionId={}，降级为空权限: {}",
                        user == null ? null : user.getSessionId(), e.getMessage());
            }
            delegate = resolved;
            loaded = true;
            return delegate;
        }
    }

    public void putUserInfo(Long tenantId, Long shopId, Long memberId, Long platformMemberId){
        this.user.setTenantId(tenantId);
        this.user.setShopId(shopId);
        this.user.setMemberId(memberId);
        this.user.setPlatformMemberId(platformMemberId);
    }
}
