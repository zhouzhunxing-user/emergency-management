package com.jtzn.emergency.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

/**
 * JWT 签发与解析工具。
 */
@Component
public class JwtUtil {

    /** 签名密钥，生产环境必须通过环境变量覆盖。 */
    private final SecretKey secretKey;

    /** 令牌有效期，单位毫秒。 */
    private final long expiration;

    public JwtUtil(@Value("${emergency.jwt.secret}") String secret,
                   @Value("${emergency.jwt.expiration}") long expiration) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expiration = expiration;
    }

    /**
     * 签发令牌。
     *
     * @param userId 用户ID
     * @param orgId 当前机构ID
     * @param username 用户名
     * @param authorities 权限列表
     * @return JWT
     */
    public String createToken(Long userId, Long orgId, String username, List<String> authorities,
                              boolean includeChildren) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .subject(username)
                .claim("userId", userId)
                .claim("orgId", orgId)
                .claim("includeChildren", includeChildren)
                .claim("authorities", authorities == null ? List.of() : authorities)
                .issuedAt(new Date(now))
                .expiration(new Date(now + expiration))
                .signWith(secretKey)
                .compact();
    }

    /**
     * 解析并校验令牌。
     *
     * @param token JWT
     * @return 令牌声明
     * @throws JwtException 令牌无效、过期或签名错误
     */
    public Claims parseToken(String token) throws JwtException {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
