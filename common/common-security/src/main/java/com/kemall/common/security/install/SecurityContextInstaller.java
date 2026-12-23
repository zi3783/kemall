package com.kemall.common.security.install;

import com.kemall.common.security.authority.AuthorityLoader;
import com.kemall.common.security.authority.LazyAuthoritySet;
import com.kemall.common.security.consumer.ConsumerSpaceLoader;
import com.kemall.common.security.consumer.LazyConsumerSpace;
import com.kemall.common.security.context.KemallAuthentication;
import com.kemall.common.security.context.LoginUser;
import com.kemall.common.security.context.UserContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 入口无关的安全上下文安装/卸载契约。
 * <p>
 * HTTP 过滤器与 Dubbo Provider 过滤器的唯一差异是"从哪里取凭据"，取到
 * {@link LoginUser} 与原始 token 后都经由本类安装：
 * 构建 {@link KemallAuthentication}（credentials 携带 rawToken，供下游 RPC 透传）
 * → 写入 SecurityContext 与 {@link UserContext}；
 * 请求结束时 {@link #clear()} 统一清理（平台线程池复用防串号，虚拟线程防残留）。
 * <p>
 * 安装时同时组装消费者空间上下文的懒加载句柄（{@link LazyConsumerSpace}）：
 * 安装阶段不访问 Redis，业务代码首次访问才触发加载。
 */
public class SecurityContextInstaller {

    private final AuthorityLoader authorityLoader;
    private final ConsumerSpaceLoader consumerSpaceLoader;

    public SecurityContextInstaller(AuthorityLoader authorityLoader,
                                    ConsumerSpaceLoader consumerSpaceLoader) {
        this.authorityLoader = authorityLoader;
        this.consumerSpaceLoader = consumerSpaceLoader;
    }

    /**
     * 安装已认证上下文。
     *
     * @param user     验签解析出的登录用户
     * @param rawToken 原始 accessToken；无凭据来源（如系统内部调用）可为 null
     */
    public KemallAuthentication install(LoginUser user, String rawToken) {
        KemallAuthentication authentication =
                new KemallAuthentication(user, new LazyAuthoritySet(authorityLoader, user), rawToken);
        SecurityContextHolder.getContext().setAuthentication(authentication);
        UserContext.set(user, new LazyConsumerSpace(consumerSpaceLoader, user));
        return authentication;
    }

    /** 清理 SecurityContext 与 UserContext（必须在请求结束 finally 中调用）。 */
    public void clear() {
        SecurityContextHolder.clearContext();
        UserContext.clear();
    }
}
