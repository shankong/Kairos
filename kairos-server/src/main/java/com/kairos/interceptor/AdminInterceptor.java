package com.kairos.interceptor;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.kairos.common.BusinessException;
import com.kairos.common.ResultCode;
import com.kairos.context.UserContext;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * <p>
 *      管理端拦截器：要求 role = 1，必须在 JwtInterceptor 之后执行
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
@Component
public class AdminInterceptor implements HandlerInterceptor {

    private static final int ADMIN_ROLE = 1;

    @Override
    public boolean preHandle(HttpServletRequest request,
                             HttpServletResponse response,
                             Object handler) {
        Integer role = UserContext.getRole();
        if (role == null || role != ADMIN_ROLE) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }
        return true;
    }
}
