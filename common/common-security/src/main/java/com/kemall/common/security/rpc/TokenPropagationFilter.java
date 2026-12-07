package com.kemall.common.security.rpc;

import com.kemall.common.security.context.KemallAuthentication;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.common.constants.CommonConstants;
import org.apache.dubbo.common.extension.Activate;
import org.apache.dubbo.rpc.Filter;
import org.apache.dubbo.rpc.Invocation;
import org.apache.dubbo.rpc.Invoker;
import org.apache.dubbo.rpc.RpcContext;
import org.apache.dubbo.rpc.RpcException;
import org.apache.dubbo.rpc.Result;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * RPC 入口过滤器（Consumer 侧）：把当前 SecurityContext 的原始 accessToken
 * 透传到下游 attachment，供 Provider 重建安全上下文。
 * <p>
 * 仅在 credentials 中携带 token 时写入；系统内部调用（无登录态）不携带任何 attachment。
 */
@Slf4j
@Activate(group = CommonConstants.CONSUMER)
public class TokenPropagationFilter implements Filter {

    @Override
    public Result invoke(Invoker<?> invoker, Invocation invocation) throws RpcException {
        if (RpcSecurityBridge.active()) {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof KemallAuthentication kemallAuth
                    && kemallAuth.getCredentials() instanceof String rawToken
                    && !rawToken.isBlank()) {
                RpcContext.getClientAttachment().setAttachment(KemallRpcHeaders.ACCESS_TOKEN, rawToken);
            }
        }
        try {
            return invoker.invoke(invocation);
        } finally {
            // 防止线程复用时 attachment 残留到下一次无关调用
            RpcContext.getClientAttachment().removeAttachment(KemallRpcHeaders.ACCESS_TOKEN);
        }
    }
}
