package com.kemall.common.security.authority;

import com.kemall.common.security.model.LoginUser;

import java.util.Set;

/**
 * 当前登录用户的权限编码加载器。
 * <p>
 * 由 {@link com.kemall.common.security.auth.LazyAuthoritySet} 在首次访问权限时触发，
 * 实现"用到才加载"。默认实现从共享 Redis 读取；签发方可用带 {@code @Primary} 的实现覆盖，
 * 在 miss 时回源 DB 并回填缓存。
 */
public interface AuthorityLoader {

    /**
     * 加载当前工作空间下的权限编码集合。加载失败应返回空集（fail-close），不得抛异常中断请求。
     */
    Set<String> loadAuthorities(LoginUser user);
}
