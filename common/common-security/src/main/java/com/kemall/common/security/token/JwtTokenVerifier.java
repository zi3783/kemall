package com.kemall.common.security.token;

import com.kemall.common.contract.constant.TokenClaimNames;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.jwt.JwtClaims;
import com.kemall.common.contract.jwt.JwtClaimsParser;
import com.kemall.common.security.context.LoginUser;

/**
 * JWT 验签门面：底层委托公共原语 {@link JwtClaimsParser}（三方唯一真源）。
 * <p>
 * {@link #verifyAccessToken} 强制校验 access 用途，供 HTTP / RPC 入口过滤器使用；
 * {@link #parseAny} 不校验用途，签发方的 refresh 流程可复用。
 */
public class JwtTokenVerifier {

    private final JwtClaimsParser parser;

    public JwtTokenVerifier(JwtClaimsParser parser) {
        this.parser = parser;
    }

    /** 验签并强制要求 access 用途，返回登录上下文。 */
    public LoginUser verifyAccessToken(String token) {
        JwtClaims claims = parser.parse(token);
        if (!TokenClaimNames.PURPOSE_ACCESS.equals(claims.getTokenPurpose())) {
            throw new BusinessException(ErrorCodes.UNAUTHORIZED);
        }
        return toLoginUser(claims);
    }

    /** 仅验签，不校验用途（refresh 等场景使用）。 */
    public JwtClaims parseAny(String token) {
        return parser.parse(token);
    }

    private LoginUser toLoginUser(JwtClaims c) {
        return LoginUser.builder()
                .userId(c.getUserId())
                .sessionId(c.getSessionId())
                .tenantId(c.getTenantId())
                .shopId(c.getShopId())
                .memberId(c.getMemberId())
                .platformMemberId(c.getPlatformMemberId())
                .build();
    }
}
