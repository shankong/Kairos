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

    /**
     * 构造 MVC 配置，注入两个拦截器
     *
     * @param jwtInterceptor   JWT 登录拦截器
     * @param adminInterceptor 管理端权限拦截器
     */
    public WebConfig(JwtInterceptor jwtInterceptor,
                     AdminInterceptor adminInterceptor) {
        this.jwtInterceptor = jwtInterceptor;
        this.adminInterceptor = adminInterceptor;
    }

    /**
     * 注册拦截器：JWT 拦截所有 /api/**（放行登录、注册、健康检查、支付回调），管理端拦截 /api/admin/**
     *
     * @param registry 拦截器注册表
     */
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
