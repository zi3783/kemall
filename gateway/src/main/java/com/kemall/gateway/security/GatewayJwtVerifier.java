package com.kemall.gateway.security;

import com.kemall.common.contract.constant.TokenClaimNames;
import com.kemall.common.contract.jwt.JwtClaims;
import com.kemall.common.contract.jwt.JwtClaimsParser;
import com.kemall.gateway.config.GatewayJwtProperties;
import io.jsonwebtoken.JwtException;
import org.springframework.stereotype.Component;

/**
 * 网关 JWT 验签器：验签原语委托公共 {@link JwtClaimsParser}，仅在此判定 tokenPurpose=ACCESS。
 */
@Component
public class GatewayJwtVerifier {

    private final JwtClaimsParser parser;

    public GatewayJwtVerifier(GatewayJwtProperties properties) {
        this.parser = new JwtClaimsParser(properties.getSecret(), properties.getIssuer(), properties.getAudience());
    }

    public JwtClaims verifyAccessToken(String token) {
        JwtClaims claims = parser.parse(token);
        if (!TokenClaimNames.PURPOSE_ACCESS.equals(claims.getTokenPurpose())) {
            throw new JwtException("tokenPurpose 不是 ACCESS");
        }
        return claims;
    }
}
