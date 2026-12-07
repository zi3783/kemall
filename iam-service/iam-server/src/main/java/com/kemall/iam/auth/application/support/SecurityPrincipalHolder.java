package com.kemall.iam.auth.application.support;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.security.context.LoginUser;
import com.kemall.common.security.context.UserContext;

/**
 * 安全上下文便捷工具：应用服务层从 {@link UserContext} 取当前登录主体。
 * <p>
 * 未认证请求会被公共 SecurityFilterChain 拦截（401），正常不会到达应用层；
 * 此处为防御性兜底，缺失时抛 {@link ErrorCodes#UNAUTHORIZED}。
 */
public final class SecurityPrincipalHolder {

    private SecurityPrincipalHolder() {
    }

    public static LoginUser current() {
        return UserContext.current().orElseThrow(() -> new BusinessException(ErrorCodes.UNAUTHORIZED));
    }

    public static Long currentUserId() {
        return current().getUserId();
    }

    public static String currentSessionId() {
        return current().getSessionId();
    }
}
