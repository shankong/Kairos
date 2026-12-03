package com.kairos.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.kairos.interceptor.AdminInterceptor;
import com.kairos.interceptor.JwtInterceptor;

/**
 * <p>
 *      Spring MVC 配置：注册 JWT 登录拦截器与管理端拦截器
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final JwtInterceptor jwtInterceptor;
    private final AdminInterceptor adminInterceptor;

    public WebConfig(JwtInterceptor jwtInterceptor,
                     AdminInterceptor adminInterceptor) {
        this.jwtInterceptor = jwtInterceptor;
        this.adminInterceptor = adminInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns(
                        "/api/auth/login",
                        "/api/health",
                        "/api/auth/register",
                        "/api/payment/notify",
                        "/api/payment/return"
                )
                .order(1);

        // JwtInterceptor 已把 role 写入 UserContext，AdminInterceptor 必须排在它后面
        registry.addInterceptor(adminInterceptor)
                .addPathPatterns("/api/admin/**")
                .order(2);
    }
}
