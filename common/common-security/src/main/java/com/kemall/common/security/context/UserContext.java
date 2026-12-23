package com.kemall.common.security.context;

import com.kemall.common.contract.consumer.ConsumerSpaceContext;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.security.consumer.LazyConsumerSpace;

import java.util.Optional;

/**
 * 请求级用户上下文（ThreadLocal，入口无关：HTTP / Dubbo Provider 均可写入）。
 * <p>
 * 除登录用户外，还持有消费者空间上下文的懒加载句柄：安装上下文时不访问 Redis，
 * 只有业务代码调用 {@link #consumerSpace()} / {@link #requiredConsumerSpace()} 时才加载。
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private static final ThreadLocal<LazyConsumerSpace> CONSUMER_SPACE_HOLDER = new ThreadLocal<>();

    public static void set(LoginUser user, LazyConsumerSpace consumerSpace) {
        HOLDER.set(user);
        CONSUMER_SPACE_HOLDER.set(consumerSpace);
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

    /**
     * 当前消费者的租户/店铺空间上下文。
     * <p>
     * 懒加载：首次调用才从 Redis 拉取，同一请求内只加载一次；
     * 未认证、无上下文或会话已失效时返回 {@link Optional#empty()}。
     */
    public static Optional<ConsumerSpaceContext> consumerSpace() {
        LazyConsumerSpace lazy = CONSUMER_SPACE_HOLDER.get();
        return lazy == null ? Optional.empty() : lazy.optional();
    }

    /**
     * 必须存在消费者空间上下文的场景使用；缺失时抛 {@link ErrorCodes#CONSUMER_SPACE_REQUIRED}。
     */
    public static ConsumerSpaceContext requiredConsumerSpace() {
        return consumerSpace()
                .orElseThrow(() -> new BusinessException(ErrorCodes.CONSUMER_SPACE_REQUIRED));
    }

    public static void clear() {
        HOLDER.remove();
        CONSUMER_SPACE_HOLDER.remove();
    }

    private UserContext() {
    }
}
