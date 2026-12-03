package com.kairos.service;

import com.kairos.dto.RegisterRequest;

public interface AuthService {
    /**
     * 注册新用户。
     *
     * @param request 注册请求 DTO
     * @return 新注册用户的 ID
     */
    Long register(RegisterRequest request);
}
