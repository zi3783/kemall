package com.kemall.common.security.rpc;

/**
 * Dubbo RPC 链路约定（attachment key 等）。
 */
public final class KemallRpcHeaders {

    /** Consumer → Provider 透传的 accessToken attachment key */
    public static final String ACCESS_TOKEN = "kemall-access-token";

    private KemallRpcHeaders() {
    }
}
