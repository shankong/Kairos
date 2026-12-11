package com.kairos.util;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * <p>
 *      JWT工具类，用于生成和解析JWT令牌
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
@Component  
public class JwtUtil {

    /**
     * JWT的密钥，用于签名和验证JWT
     */
    private final SecretKey key;

    /**
     * JWT的过期时间，单位为小时
     */
    private final Duration expiration;

    /**
     * 构造函数，使用Spring的@Value注解从配置文件中获取JWT的密钥和过期时间
     * @param secret
     * @param expirationHours
     */
    private JwtUtil(@Value("${jwt.secret}") String secret, 
                    @Value("${jwt.expiration-hours:2}") long expirationHours) {

        // HS256 要求密钥至少 256 bit（32 字节），太短会抛 WeakKeyException
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expiration = Duration.ofHours(expirationHours);
    }

    /**
     * 生成JWT令牌
     * @param userId
     * @param role
     * @return
     */
    public String generateToken(Long userId, Integer role){

        Date now = new Date();

        /**
         * 设置JWT的签发时间为当前时间
         */
        Date expiresAt  = new Date(now.getTime() + expiration.toMillis()); 

        return Jwts.builder()
                .subject(String.valueOf(userId)) // 设置JWT的主题为用户ID
                .claim("role", role) // 添加自定义声明，存储用户角色
                .id(UUID.randomUUID().toString())  // jti，登出时和 Redis 里的值比对
                .issuedAt(now) // 设置JWT的签发时间
                .expiration(expiresAt) // 设置JWT的过期时间
                .signWith(key, Jwts.SIG.HS256) // 使用密钥进行签名
                .compact(); // 生成JWT字符串
    }

    /**
     * 解析JWT令牌
     * @param token
     * @return
     */
    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * 从JWT声明中获取用户ID
     * @param claims
     * @return
     */
    public Long getUserId(Claims claims) {
        return Long.valueOf(claims.getSubject());
    }

    /**
     * 从JWT声明中获取用户角色
     * @param claims
     * @return
     */
    public Integer getRole(Claims claims) {
        return claims.get("role", Integer.class);
    }

    /**
     * 从JWT声明中获取JWT ID（jti）
     * @param claims
     * @return
     */
    public String getJti(Claims claims) {
        return claims.getId();
    }

    /**
     * 拼接用户在 Redis 白名单中的 key
     *
     * @param userId 用户 id
     * @return String Redis key，形如 auth:token:{userId}
     */
    public String getAuthKeys(Long userId){
        return "auth:token:" + userId;
    }
    
}
