package com.kairos.module.auth.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * <p>
 *      注册请求 DTO
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
@Data
public class RegisterRequest {

    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 20, message = "用户名长度需在 3–20 位")
    @Pattern(regexp = "^[a-zA-Z0-9_]+$", message = "用户名只能包含字母、数字、下划线")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 32, message = "密码长度需在 6–32 位")
    private String password;

    @NotBlank(message = "确认密码不能为空")
    @Size(min = 6, max = 32, message = "确认密码长度需在 6–32 位")
    private String confirmPassword;

    @Size(max = 50, message = "昵称最长 50 位")
    private String nickname;

    @Pattern(regexp = "^$|^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    /**
     * 两次密码一致性校验。
     * Jakarta Validation 没有内置的跨字段注解，这里用属性级 @AssertTrue；
     * 任一密码为空时返回 true，交给 @NotBlank 报错，避免重复提示。
     */
    @AssertTrue(message = "两次输入的密码不一致")
    public boolean isPasswordConfirmed() {
        return password == null || confirmPassword == null
                || password.equals(confirmPassword);
    }
}
