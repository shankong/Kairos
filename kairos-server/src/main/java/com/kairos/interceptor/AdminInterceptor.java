package com.kairos.interceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.kairos.common.context.UserContext;
import com.kairos.common.exception.BusinessException;
import com.kairos.common.result.ResultCode;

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

    /** 管理员角色值，role = 1 表示管理员 */
    private static final int ADMIN_ROLE = 1;

    /**
     * 校验当前用户是否为管理员，非管理员抛 FORBIDDEN
     *
     * @return boolean 是否放行
     */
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
