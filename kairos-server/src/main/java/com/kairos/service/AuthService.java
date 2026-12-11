package com.kairos.service;

import com.kairos.dto.LoginRequest;
import com.kairos.dto.LoginResponse;
import com.kairos.dto.RegisterRequest;

/**
 * <p>
 *      用户管理服务
 * </p>
 * 
 * @author shankong
 * @since 2026-12-03
 */
public interface AuthService {
    /**
     * 注册新用户。
     *
     * @param request 注册请求 DTO
     * @return Long 新注册用户的 ID
     */
    Long register(RegisterRequest request);

    /**
     * 用户登陆
     * 
     * @param request 登陆请求 DTO
     * @return LoginResponse 返回给前端的登陆返回体 
     */
    LoginResponse login(LoginRequest request);

    /**
     * 用户退出登陆
     * 
     * @param userId 用户 id
     * @param jti JWT 的唯一编号
     */
    void logout(Long userId, String jti);
}
