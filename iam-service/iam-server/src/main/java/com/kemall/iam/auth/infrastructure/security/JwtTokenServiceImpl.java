package com.kemall.iam.auth.infrastructure.security;

import com.kemall.common.contract.jwt.JwtClaims;
import com.kemall.common.security.token.JwtTokenVerifier;
import com.kemall.iam.api.dto.auth.TokenInfo;
import com.kemall.iam.auth.application.port.JwtTokenService;
import com.kemall.iam.auth.domain.model.TokenClaims;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtTokenServiceImpl implements JwtTokenService {

    private final SecretKey secretKey;
    private final long accessTokenExpiration;
    private final long refreshTokenExpiration;
    private final String issuer;
    private final String audience;
    /** 验签委托公共原语（三方唯一真源），签发仅保留生成逻辑 */
    private final JwtTokenVerifier jwtTokenVerifier;

    public JwtTokenServiceImpl(
            @Value("${kemall.security.jwt.secret}") String secret,
            @Value("${kemall.security.jwt.access-expiration}") long accessTokenExpiration,
            @Value("${kemall.security.jwt.refresh-expiration}") long refreshTokenExpiration,
            @Value("${kemall.security.jwt.issuer}") String issuer,
            @Value("${kemall.security.jwt.audience}") String audience,
            JwtTokenVerifier jwtTokenVerifier) {

        this.secretKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
        this.accessTokenExpiration = accessTokenExpiration;
        this.refreshTokenExpiration = refreshTokenExpiration;
        this.issuer = issuer;
        this.audience = audience;
        this.jwtTokenVerifier = jwtTokenVerifier;
    }

    @Override
    public String generateAccessToken(TokenClaims claims) {
        return generateToken(claims, "ACCESS", accessTokenExpiration);
    }

    @Override
    public String generateRefreshToken(TokenClaims claims) {
        return generateToken(claims, "REFRESH", refreshTokenExpiration);
    }

    private String generateToken(TokenClaims claims, String tokenPurpose, long expiration) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(issuer)
                .subject(String.valueOf(claims.getUserId()))
                .audience()
                .add(audience)
                .and()
                .claim("sessionId", claims.getSessionId())
                .claim("tenantId", claims.getTenantId())
                .claim("shopId", claims.getShopId())
                .claim("memberId", claims.getMemberId())
                .claim("platformMemberId", claims.getPlatformMemberId())
                .claim("tokenPurpose", tokenPurpose)
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(expiration)))
                .signWith(secretKey)
                .compact();
    }

    @Override
    public TokenClaims parseToken(String token) {
        JwtClaims c = jwtTokenVerifier.parseAny(token);
        return TokenClaims.builder()
                .userId(c.getUserId())
                .sessionId(c.getSessionId())
                .tenantId(c.getTenantId())
                .shopId(c.getShopId())
                .memberId(c.getMemberId())
                .platformMemberId(c.getPlatformMemberId())
                .tokenPurpose(c.getTokenPurpose())
                .build();
    }

    @Override
    public boolean validateToken(String token) {
        try {
            jwtTokenVerifier.parseAny(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public TokenInfo createToken(TokenClaims claims) {
        String accessToken = generateAccessToken(claims);
        String refreshToken = generateRefreshToken(claims);
        return TokenInfo.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(accessTokenExpiration)
                .refreshExpiresIn(refreshTokenExpiration)
                .build();
    }
}
