package com.kemall.common.security.rpc;

import com.kemall.common.security.install.SecurityContextInstaller;
import com.kemall.common.security.token.JwtTokenVerifier;
import lombok.extern.slf4j.Slf4j;

/**
 * Dubbo Filter 与 Spring 上下文之间的桥。
 * <p>
 * Dubbo Filter 由 SPI（ExtensionLoader）实例化，不归 Spring 管理，无法直接注入 bean；
 * {@code RpcSecurityConfiguration} 在容器启动时把依赖绑定到此静态桥，关闭时解绑。
 * 未绑定（无 Spring 装配或 rpc.enabled=false）时过滤器全部短路放行。
 */
@Slf4j
public final class RpcSecurityBridge {

    private static volatile JwtTokenVerifier tokenVerifier;
    private static volatile SecurityContextInstaller installer;
    private static volatile boolean enabled = false;

    private RpcSecurityBridge() {
    }

    static void bind(JwtTokenVerifier verifier, SecurityContextInstaller contextInstaller) {
        tokenVerifier = verifier;
        installer = contextInstaller;
        enabled = true;
        log.info("[SEC] Dubbo 安全过滤器已绑定（token 验签 + 上下文重建）");
    }

    static void unbind() {
        enabled = false;
        tokenVerifier = null;
        installer = null;
    }

    public static boolean active() {
        return enabled;
    }

    public static JwtTokenVerifier tokenVerifier() {
        return tokenVerifier;
    }

    public static SecurityContextInstaller installer() {
        return installer;
    }
}
