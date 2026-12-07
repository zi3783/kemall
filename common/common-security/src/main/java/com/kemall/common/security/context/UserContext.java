package com.kemall.common.security.context;

import java.util.Optional;

/**
 * 请求级用户上下文（ThreadLocal，入口无关：HTTP / Dubbo Provider 均可写入）。
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    public static void set(LoginUser user) {
        HOLDER.set(user);
    }

    public static Optional<LoginUser> current() {
        return Optional.ofNullable(HOLDER.get());
    }

    public static LoginUser required() {
        LoginUser user = HOLDER.get();
        if (user == null) {
            throw new IllegalStateException("当前请求未认证");
        }
        return user;
    }

    public static Long currentUserId() {
        return current().map(LoginUser::getUserId).orElse(null);
    }

    public static Long currentTenantId() {
        return current().map(LoginUser::getTenantId).orElse(null);
    }

    public static void clear() {
        HOLDER.remove();
    }

    private UserContext() {
    }
}
