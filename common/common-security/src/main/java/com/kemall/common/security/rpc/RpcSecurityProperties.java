package com.kemall.common.security.rpc;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * RPC 入口安全配置（前缀 {@code kemall.security.rpc}）。
 */
@Data
@ConfigurationProperties(prefix = "kemall.security.rpc")
public class RpcSecurityProperties {

    /** 是否启用 Dubbo 入口过滤器（token 透传 + 重建安全上下文） */
    private boolean enabled = true;
}
