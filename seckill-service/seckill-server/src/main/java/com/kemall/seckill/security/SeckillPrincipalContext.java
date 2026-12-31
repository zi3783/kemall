package com.kemall.seckill.security;

import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.seckill.error.SeckillBusinessException;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;

/**
 * 反应式登录态读写入口（替代 common-security 的 ThreadLocal 版 {@code UserContext}）。
 */
public final class SeckillPrincipalContext {

    private static final String KEY = SeckillPrincipal.class.getName();

    private SeckillPrincipalContext() {
    }

    public static Context put(Context context, SeckillPrincipal principal) {
        return context.put(KEY, principal);
    }

    /**
     * 当前请求主体；未认证时抛 401。
     */
    public static Mono<SeckillPrincipal> required() {
        return Mono.deferContextual(contextView -> {
            if (contextView.hasKey(KEY)) {
                return Mono.just(contextView.get(KEY));
            }
            return Mono.error(new SeckillBusinessException(ErrorCodes.UNAUTHORIZED));
        });
    }
}
