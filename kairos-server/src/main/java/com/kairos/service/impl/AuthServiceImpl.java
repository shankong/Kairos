package com.kairos.service.impl;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.kairos.common.BusinessException;
import com.kairos.common.ResultCode;
import com.kairos.dto.RegisterRequest;
import com.kairos.entity.User;
import com.kairos.mapper.UserMapper;
import com.kairos.service.AuthService;

import jakarta.annotation.Resource;

@Service 
public class AuthServiceImpl implements AuthService {

    @Resource 
    private UserMapper userMapper;
    @Resource 
    private PasswordEncoder passwordEncoder;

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

        //1. 用户名查重，存在则抛 BusinessException(USERNAME_EXISTS) 异常
        User existingUser = userMapper.selectUserByUsername(username);
        if (existingUser != null) {
            throw new BusinessException(ResultCode.USERNAME_EXISTS);
        }

        //2. 构造User实体：密码 BCrypt 加密，role=0，status=1
        User newUser = new User();
        newUser.setUsername(username);
        newUser.setPassword(passwordEncoder.encode(password));
        newUser.setNickname(nickname);
        newUser.setPhone(phone);
        newUser.setRole(0);
        newUser.setStatus(1);

        //3. 插入数据库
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

        //4. 返回新注册用户的ID
        return newUser.getId();
    }
    
}
