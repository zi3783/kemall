package com.kemall.common.security.rpc;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.security.install.SecurityContextInstaller;
import com.kemall.common.security.token.JwtTokenVerifier;
import io.jsonwebtoken.JwtException;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.common.constants.CommonConstants;
import org.apache.dubbo.common.extension.Activate;
import org.apache.dubbo.rpc.Filter;
import org.apache.dubbo.rpc.Invocation;
import org.apache.dubbo.rpc.Invoker;
import org.apache.dubbo.rpc.RpcContext;
import org.apache.dubbo.rpc.RpcException;
import org.apache.dubbo.rpc.Result;

/**
 * RPC 入口过滤器（Provider 侧）：从 attachment 解析 accessToken 并重建安全上下文。
 * <p>
 * 语义约定：
 * <ul>
 *   <li>attachment 无 token → 直接放行（定时任务、系统内部调用的合法路径），
 *       由方法级 {@code @PreAuthorize} / {@code UserContext.required()} 兜底</li>
 *   <li>有 token 且验签通过 → 经 {@link SecurityContextInstaller} 安装上下文</li>
 *   <li>有 token 但验签失败（过期/签名错/用途不符）→ 快速失败，不静默降级为匿名</li>
 * </ul>
 * 前提：Dubbo 端口仅内网可达（不经网关）；网络不隔离的环境应关闭无 token 放行或收紧为强制校验。
 */
@Slf4j
@Activate(group = CommonConstants.PROVIDER)
public class TokenAuthenticationFilter implements Filter {

    @Override
    public Result invoke(Invoker<?> invoker, Invocation invocation) throws RpcException {
        boolean installed = false;
        if (RpcSecurityBridge.active()) {
            String token = RpcContext.getServerAttachment().getAttachment(KemallRpcHeaders.ACCESS_TOKEN);
            if (token != null && !token.isBlank()) {
                try {
                    var user = RpcSecurityBridge.tokenVerifier().verifyAccessToken(token);
                    RpcSecurityBridge.installer().install(user, token);
                    installed = true;
                } catch (BusinessException | JwtException | IllegalArgumentException e) {
                    log.warn("[SEC] RPC token 认证失败 service={} method={}: {}",
                            invoker.getInterface().getName(), invocation.getMethodName(), e.getMessage());
                    throw new RpcException("RPC token 无效: " + e.getMessage(), e);
                }
            }
        }
        try {
            return invoker.invoke(invocation);
        } finally {
            if (installed) {
                RpcSecurityBridge.installer().clear();
            }
        }
    }
}
