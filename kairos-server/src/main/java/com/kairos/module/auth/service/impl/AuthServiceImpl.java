package com.kairos.module.auth.service.impl;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import jakarta.annotation.Resource;

import io.jsonwebtoken.Claims;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.kairos.common.exception.BusinessException;
import com.kairos.common.result.ResultCode;
import com.kairos.common.util.JwtUtil;
import com.kairos.module.auth.dto.LoginRequest;
import com.kairos.module.auth.dto.LoginResponse;
import com.kairos.module.auth.dto.RegisterRequest;
import com.kairos.module.auth.service.AuthService;
import com.kairos.module.user.entity.User;
import com.kairos.module.user.mapper.UserMapper;
import com.kairos.module.user.vo.UserVO;

@Service
public class AuthServiceImpl implements AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);

    @Resource
    private UserMapper userMapper;
    @Resource
    private PasswordEncoder passwordEncoder;
    @Resource
    private JwtUtil jwtUtil;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Transactional
    @Override
    public Long register(RegisterRequest request) {

        String username = request.getUsername();
        String password = request.getPassword();
        String nickname = StringUtils.hasText(request.getNickname())
                ? request.getNickname()
                : username;
        String phone = StringUtils.hasText(request.getPhone())
                ? request.getPhone()
                : null;

        // 1. 用户名查重，存在则抛 BusinessException(USERNAME_EXISTS) 异常
        User existingUser = userMapper.selectUserByUsername(username);
        if (existingUser != null) {
            throw new BusinessException(ResultCode.USERNAME_EXISTS);
        }

        // 2. 构造User实体：密码 BCrypt 加密，role=0，status=1
        User newUser = new User();
        newUser.setUsername(username);
        newUser.setPassword(passwordEncoder.encode(password));
        newUser.setNickname(nickname);
        newUser.setPhone(phone);
        newUser.setRole(0);
        newUser.setStatus(1);

        // 3. 插入数据库
        try {
            userMapper.insert(newUser);
        } catch (DuplicateKeyException e) {
            /**
             * 并发注册时，可能会出现两个线程同时检查用户名不存在，然后同时插入数据库，导致唯一索引冲突
             * 这里接住异常，抛出 BusinessException(USERNAME_EXISTS) 异常，提示用户名已存在
             * 不然会返回 500 错误码，前端无法区分是用户名已存在还是其他错误
             */
            throw new BusinessException(ResultCode.USERNAME_EXISTS);
        }

        // 4. 返回新注册用户的ID
        return newUser.getId();
    }

    @Override
    public LoginResponse login(LoginRequest request) {
        String username = request.getUsername();
        String password = request.getPassword();

        // 1. 查看用户是否存在，不存在则抛 BusinessException(LOGIN_FAILED) 异常
        User existingUser = userMapper.selectUserByUsername(username);
        if(existingUser == null) {
            throw new BusinessException(ResultCode.LOGIN_FAILED);
        }

        // 2. 比较密码是否正确，密码错误则抛 BusinessException(LOGIN_FAILED) 异常
        if(!passwordEncoder.matches(password, existingUser.getPassword())){
            throw new BusinessException(ResultCode.LOGIN_FAILED);
        }

        // 3. 查看 status，0 禁用，1 正常
        if(existingUser.getStatus() == 0){
            throw new BusinessException(ResultCode.LOGIN_FAILED);
        }

        // 4. 签发 token
        String token = jwtUtil.generateToken(existingUser.getId(), existingUser.getRole());

        // 5. 解析 token，将 jti 存入 Redis
        Claims claims = jwtUtil.parse(token);
        String key = jwtUtil.getAuthKeys(existingUser.getId());
        Duration ttl = Duration.between(Instant.now(), claims.getExpiration().toInstant());
        stringRedisTemplate.opsForValue().set(key, jwtUtil.getJti(claims), ttl);

        // 6. 返回响应
        return LoginResponse.from(existingUser, token);
    }


    private static final DefaultRedisScript<Long> LOGOUT_SCRIPT =
        new DefaultRedisScript<>("""
                if redis.call('GET', KEYS[1]) == ARGV[1] then
                    return redis.call('DEL', KEYS[1])
                end
                return 0
                """, Long.class);
    @Override
    public void logout(Long userId, String jti) {
        String key = jwtUtil.getAuthKeys(userId);
        Long deleted = stringRedisTemplate.execute(LOGOUT_SCRIPT, List.of(key), jti);
        log.info("logout userId={}, whitelistDeleted={}", userId, deleted);
    }

    @Override
    public UserVO getCurrentUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            // token 白名单仍存在但用户已被删除，按未登录处理
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        return UserVO.from(user);
    }
}
