package com.kairos.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.kairos.entity.User;

import jakarta.annotation.Resource;

@SpringBootTest 
@Transactional
public class UserMapperTest {

    @Resource 
    private UserMapper userMapper;

    @Test 
    void testInsertUser(){
        // 创建一个新的用户对象
        User user = new User();
        user.setUsername("testuser");
        user.setPassword("123456");
        user.setNickname("测试用户");
        user.setPhone("1234567890");
        user.setRole(0); // 假设0表示普通用户
        user.setStatus(1); // 假设1表示启用状态

        // 插入用户到数据库
        int rows = userMapper.insert(user);
        assertEquals(1, rows, "插入用户失败"); // 确认插入成功
    }
    
    @Test 
    void testSelectUserById(){
        // 假设我们已经有一个用户ID为2的用户
        Long userId = 2L;
        User user = userMapper.selectById(userId);
        assertEquals("testuser", user.getUsername(), "用户名不匹配");
        System.out.println("查询到的用户信息: " + user);
    }

    @Test 
    void testDeleteUserById(){
        // 假设我们要删除用户ID为2的用户
        Long userId = 2L;
        int rows = userMapper.deleteById(userId);
        assertEquals(1, rows, "删除用户失败");
    }

    @Test
    void BCryptPasswordTest() {
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        String password = "123456";
        String encodedPassword = passwordEncoder.encode(password);
        System.out.println("原始密码: " + password);
        System.out.println("BCrypt加密后的密码: " + encodedPassword);
    }
        
}
