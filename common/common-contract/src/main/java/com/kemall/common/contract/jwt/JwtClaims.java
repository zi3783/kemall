package com.kemall.common.contract.jwt;

import lombok.Builder;
import lombok.Getter;

/**
 * JWT 载荷（验签后的原始 claims）。
 * <p>
 * 纯契约模型，不绑定 Spring Security，供 gateway / common-security / 签发方共用。
 * access 与 refresh token 均可解析为该模型，用途由调用方按 {@link #tokenPurpose} 判定。
 */
@Getter
@Builder
public class JwtClaims {

    private final Long userId;

    private final String sessionId;

    private final Long tenantId;

    private final Long shopId;

    private final Long memberId;

    private final Long platformMemberId;

    /** ACCESS / REFRESH */
    private final String tokenPurpose;
}
