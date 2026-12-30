package com.kairos.module.user.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.annotation.Resource;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import com.kairos.module.user.entity.User;
import com.kairos.support.KairosIntegration;

@KairosIntegration
@Transactional
public class UserMapperIT {

    @Resource
    private UserMapper userMapper;

    @Test
    void testInsertUser() {
        insertFixture();
    }

    private Long insertFixture() {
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
        return user.getId();
    }

    @Test
    void testSelectUserById() {
        Long userId = insertFixture();
        User user = userMapper.selectById(userId);
        assertEquals("testuser", user.getUsername(), "用户名不匹配");
    }

    @Test
    void testDeleteUserById() {
        Long userId = insertFixture();
        int rows = userMapper.deleteById(userId);
        assertEquals(1, rows, "删除用户失败");
    }

    @Test
    void BCryptPasswordTest() {
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        String password = "123456";
        String encodedPassword = passwordEncoder.encode(password);
        assertTrue(passwordEncoder.matches(password, encodedPassword));
    }

}
