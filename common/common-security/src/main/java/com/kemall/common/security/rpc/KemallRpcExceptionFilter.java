package com.kemall.common.security.rpc;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.common.constants.CommonConstants;
import org.apache.dubbo.common.extension.Activate;
import org.apache.dubbo.rpc.Filter;
import org.apache.dubbo.rpc.Invocation;
import org.apache.dubbo.rpc.Invoker;
import org.apache.dubbo.rpc.RpcException;
import org.apache.dubbo.rpc.Result;
import org.springframework.security.access.AccessDeniedException;

/**
 * RPC Provider 异常出口过滤器：将业务异常统一转换为 {@link RpcException}。
 *
 * <p>转换规则：</p>
 * <ul>
 *   <li>已是 {@link RpcException} → 直接透传（包括 {@link TokenAuthenticationFilter}
 *       已转换的 token 认证失败异常）</li>
 *   <li>{@link AccessDeniedException}（方法级 {@code @PreAuthorize} 拒绝）→
 *       {@code RpcException("40300:" + message)}</li>
 *   <li>{@link BusinessException} → {@code RpcException("code:" + message)}</li>
 *   <li>其他 Exception → {@code RpcException("50000:SYSTEM_ERROR")}</li>
 * </ul>
 *
 * <p>order=-10000 确保在 Provider Filter 链最外层，包裹 token 认证、方法权限与
 * 业务执行的全部异常。</p>
 */
@Slf4j
@Activate(group = CommonConstants.PROVIDER, order = -10000)
public class KemallRpcExceptionFilter implements Filter {

    @Override
    public Result invoke(Invoker<?> invoker, Invocation invocation) throws RpcException {
        try {
            return invoker.invoke(invocation);
        } catch (RpcException e) {
            // 已转换的 RpcException（TokenAuthenticationFilter 等）直接透传
            throw e;
        } catch (AccessDeniedException e) {
            throw new RpcException(ErrorCodes.FORBIDDEN.getCode() + ":" + e.getMessage());
        } catch (BusinessException e) {
            throw new RpcException(e.getCode() + ":" + e.getMessage());
        } catch (Exception e) {
            log.error("[SEC] RPC Provider 未预期异常 service={} method={}",
                    invoker.getInterface().getName(), invocation.getMethodName(), e);
            throw new RpcException(ErrorCodes.SYSTEM_ERROR.getCode() + ":" + ErrorCodes.SYSTEM_ERROR.getMessage());
        }
    }
}
