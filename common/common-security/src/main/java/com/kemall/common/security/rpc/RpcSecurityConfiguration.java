package com.kemall.common.security.rpc;

import com.kemall.common.security.install.SecurityContextInstaller;
import com.kemall.common.security.token.JwtTokenVerifier;
import org.apache.dubbo.rpc.RpcContext;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;

/**
 * RPC 入口装配：classpath 存在 Dubbo 且 {@code kemall.security.rpc.enabled=true}（默认）时，
 * 将验签与上下文安装能力绑定到 {@link RpcSecurityBridge}，供 SPI 实例化的过滤器使用。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(RpcContext.class)
@ConditionalOnProperty(prefix = "kemall.security.rpc", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class RpcSecurityConfiguration implements InitializingBean, DisposableBean {

    private final JwtTokenVerifier tokenVerifier;

    private final SecurityContextInstaller securityContextInstaller;

    public RpcSecurityConfiguration(JwtTokenVerifier tokenVerifier,
                                    SecurityContextInstaller securityContextInstaller) {
        this.tokenVerifier = tokenVerifier;
        this.securityContextInstaller = securityContextInstaller;
    }

    @Override
    public void afterPropertiesSet() {
        RpcSecurityBridge.bind(tokenVerifier, securityContextInstaller);
    }

    @Override
    public void destroy() {
        RpcSecurityBridge.unbind();
    }
}
