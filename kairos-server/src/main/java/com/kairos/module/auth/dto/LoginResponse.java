package com.kairos.module.auth.dto;

import lombok.Builder;
import lombok.Data;

import com.kairos.module.user.entity.User;

/**
 * <p>
 *      登录响应 DTO
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
@Data
@Builder
public class LoginResponse {

    private Long userId;
    private String username;
    private String nickname;
    private Integer role;
    private String token;

    /**
     * 实体转 DTO，集中处理字段映射，避免每个 Service 重复手写。
     * 注意：永远不要把 password 映射进来。
     */
    public static LoginResponse from(User user, String token) {
        if (user == null) {
            return null;
        }
        return LoginResponse.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .nickname(user.getNickname())
                .role(user.getRole())
                .token(token)
                .build();
    }
}
