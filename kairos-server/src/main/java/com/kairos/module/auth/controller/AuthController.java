package com.kairos.module.auth.controller;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.kairos.common.context.UserContext;
import com.kairos.common.exception.BusinessException;
import com.kairos.common.result.Result;
import com.kairos.common.result.ResultCode;
import com.kairos.module.auth.dto.LoginRequest;
import com.kairos.module.auth.dto.LoginResponse;
import com.kairos.module.auth.dto.RegisterRequest;
import com.kairos.module.auth.service.AuthService;
import com.kairos.module.user.vo.UserVO;


@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Resource
    private AuthService authService;

    /**
     * <p>
     *      用户注册接口
     * </p>
     *
     * @param request 注册请求对象，包含用户名、密码、昵称、手机号等信息
     * @return Result<Long> 返回新注册用户的ID
     */
    @PostMapping("/register")
    public Result<Long> register(@Valid @RequestBody RegisterRequest request) {
        /**
         * 这里不需要判空
         * 因为 @Valid 注解会自动进行参数校验
         * 如果参数不合法，会抛出 MethodArgumentNotValidException 异常，返回 400 错误码
         */
        return Result.ok(authService.register(request));
    }

    /**
     * <p>
     *      用户登陆接口
     * </p>
     *
     * @param request 登陆请求对象，包含用户名、密码
     * @return Result<LoginResponse> 返回用户登陆的响应体
     */
    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return Result.ok(authService.login(request));
    }

    /**
     * <p>
     *      用户退出接口
     * </p>
     */
    @PostMapping("/logout")
    public Result<Void> logout() {
        UserContext.LoginUser user = UserContext.get();
        if(user == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        authService.logout(user.userId(), user.jti());
        return Result.ok();
    }

    /**
     * <p>
     *      获取当前用户登陆信息
     * </p>
     *
     * @return Result<UserVO> 当前登录用户信息，不包含敏感字段
     */
    @GetMapping("/me")
    public Result<UserVO> getCurrentUser() {
        UserContext.LoginUser user = UserContext.get();
        if (user == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        return Result.ok(authService.getCurrentUser(user.userId()));
    }
}
