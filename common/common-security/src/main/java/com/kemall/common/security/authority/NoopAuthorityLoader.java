package com.kemall.common.security.authority;

import com.kemall.common.security.context.LoginUser;

import java.util.Set;

/**
 * 兜底实现：无权限数据源时返回空集。
 * <p>
 * 仅当 classpath 无 Redis 且无其他 {@link AuthorityLoader} 实现时生效，
 * 保证容器中始终有一个 {@link AuthorityLoader} bean 可供过滤器注入。
 */
public class NoopAuthorityLoader implements AuthorityLoader {

    @Override
    public Set<String> loadAuthorities(LoginUser user) {
        return Set.of();
    }
}
