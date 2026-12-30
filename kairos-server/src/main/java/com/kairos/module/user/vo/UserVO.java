package com.kairos.module.user.vo;

import java.time.LocalDateTime;

import lombok.Builder;
import lombok.Data;

import com.kairos.module.user.entity.User;

/**
 * <p>
 *      当前登录用户信息 VO
 *      用于 /api/auth/me 等接口，不包含密码等敏感字段
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
@Data
@Builder
public class UserVO {

    private Long userId;
    private String username;
    private String nickname;
    private String phone;
    private Integer role;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    /**
     * 实体转 VO，集中处理字段映射，避免每个 Service 重复手写。
     * 注意：永远不要把 password 映射进来。
     */
    public static UserVO from(User user) {
        if (user == null) {
            return null;
        }
        return UserVO.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .nickname(user.getNickname())
                .phone(user.getPhone())
                .role(user.getRole())
                .status(user.getStatus())
                .createTime(user.getCreateTime())
                .updateTime(user.getUpdateTime())
                .build();
    }
}
