package com.kemall.common.contract.jwt;

import com.kemall.common.contract.constant.TokenClaimNames;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;

/**
 * JWT 验签原语：三方唯一真源（common-security / gateway / 签发方共用）。
 * <p>
 * 仅做验签 + iss/aud 校验 + claims 提取，<b>不校验 tokenPurpose</b>，
 * 因此 access / refresh token 均可解析；用途校验由调用方按需完成。
 * <p>
 * 纯 Java，无 Spring 依赖，gateway（WebFlux）可直接构造使用。
 */
public class JwtClaimsParser {

    /** build 后不可变且线程安全，构造期构建一次复用，避免每次验签重复构建 parser。 */
    private final JwtParser parser;

    public JwtClaimsParser(String base64Secret, String issuer, String audience) {
        if (base64Secret == null || base64Secret.isBlank()) {
            throw new IllegalStateException("jwt secret 未配置");
        }
        SecretKey secretKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(base64Secret));
        this.parser = Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(issuer)
                .requireAudience(audience)
                .build();
    }

    /**
     * 解析并验签，返回载荷。tokenPurpose 由调用方判定。
     */
    public JwtClaims parse(String token) {
        Claims claims = parser.parseSignedClaims(token).getPayload();

        return JwtClaims.builder()
                .userId(toLong(claims.getSubject()))
                .sessionId(claims.get(TokenClaimNames.SESSION_ID, String.class))
                .tenantId(toLong(claims.get(TokenClaimNames.TENANT_ID)))
                .shopId(toLong(claims.get(TokenClaimNames.SHOP_ID)))
                .memberId(toLong(claims.get(TokenClaimNames.MEMBER_ID)))
                .platformMemberId(toLong(claims.get(TokenClaimNames.PLATFORM_MEMBER_ID)))
                .tokenPurpose(claims.get(TokenClaimNames.TOKEN_PURPOSE, String.class))
                .build();
    }

    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        String s = value.toString();
        return s.isBlank() ? null : Long.valueOf(s);
    }
}
