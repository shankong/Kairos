package com.kairos.interceptor;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.kairos.common.BusinessException;
import com.kairos.common.ResultCode;
import com.kairos.context.UserContext;
import com.kairos.util.JwtUtil;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * <p>
 *      JWT拦截器：校验 token、Redis 白名单，并把当前用户写入 UserContext
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
@Component
public class JwtInterceptor implements HandlerInterceptor {

    /**
     * Redis中存储认证信息的前缀
     */
    private static final String AUTH_KEY_PREFIX = "auth:token:";
    private static final String BEARER_PREFIX = "Bearer ";

    /** 活动列表/详情允许匿名访问，但只放行 GET */
    private static final String PUBLIC_ACTIVITY_PATH = "/api/seckill/activities";

    private final JwtUtil jwtUtil;
    private final StringRedisTemplate redisTemplate;

    public JwtInterceptor(JwtUtil jwtUtil,
                          StringRedisTemplate redisTemplate) {
        this.jwtUtil = jwtUtil;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean preHandle(HttpServletRequest request,
                             HttpServletResponse response,
                             Object handler) {
        // addPathPatterns 不能按 HTTP 方法匹配，所以这里对 GET 活动接口单独放行
        if ("GET".equalsIgnoreCase(request.getMethod())
                && request.getRequestURI().startsWith(PUBLIC_ACTIVITY_PATH)) {
            return true;
        }

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }

        String token = header.substring(BEARER_PREFIX.length()).trim();

        Claims claims;
        try {
            claims = jwtUtil.parse(token); // 验签名 + 过期时间
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }

        Long userId = jwtUtil.getUserId(claims);
        String jti = jwtUtil.getJti(claims);

        // Redis 白名单：登出后 key 被删或 jti 对不上，立即失效
        String cachedJti = redisTemplate.opsForValue().get(AUTH_KEY_PREFIX + userId);
        if (cachedJti == null || !cachedJti.equals(jti)) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }

        UserContext.set(userId, jwtUtil.getRole(claims), jwtUtil.getJti(claims));
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request,
                                HttpServletResponse response,
                                Object handler, Exception ex) {
        // ThreadLocal 必须清理，线程池复用时会串号
        UserContext.clear();
    }
}
