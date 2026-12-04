package com.kairos.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kairos.entity.User;
import com.kairos.mapper.UserMapper;
import com.kairos.service.AuthService;
import com.kairos.util.JwtUtil;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
        "jwt.secret=logout-test-secret-at-least-32-bytes-long",
        "spring.data.redis.database=15"
})
class LogoutIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;
    private static final String AUTH_KEY_PREFIX = "auth:token:";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private AuthService authService;

    private final List<Long> createdUserIds = new ArrayList<>();

    @AfterEach
    void cleanRedisWhitelist() {
        createdUserIds.forEach(userId -> redisTemplate.delete(AUTH_KEY_PREFIX + userId));
    }

    private String uniqueUsername(String prefix) {
        return prefix + (System.nanoTime() % 1_000_000);
    }

    private User createUser(String username, String rawPassword, int status) {
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setNickname("退出测试用户");
        user.setPhone("13800138000");
        user.setRole(0);
        user.setStatus(status);
        userMapper.insert(user);
        createdUserIds.add(user.getId());
        return user;
    }

    private String loginToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("token").asText();
    }

    private ResultActions logout(String token) throws Exception {
        return mockMvc.perform(post("/api/auth/logout")
                .header("Authorization", "Bearer " + token));
    }

    @Test
    void logoutDeletesWhitelistAndRejectsOldToken() throws Exception {
        User user = createUser(uniqueUsername("out_"), "123456", 1);
        String token = loginToken(user.getUsername(), "123456");
        String key = AUTH_KEY_PREFIX + user.getId();

        assertEquals(jwtUtil.getJti(jwtUtil.parse(token)),
                redisTemplate.opsForValue().get(key));

        logout(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        assertNull(redisTemplate.opsForValue().get(key));

        // 同一个 token 再次退出，应该被拦截器直接拒绝
        logout(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @Test
    void logoutWithStaleJtiKeepsNewSession() {
        User user = createUser(uniqueUsername("race_"), "123456", 1);
        String key = AUTH_KEY_PREFIX + user.getId();
        redisTemplate.opsForValue().set(key, "new-jti", Duration.ofMinutes(5));

        authService.logout(user.getId(), "old-jti");
        assertEquals("new-jti", redisTemplate.opsForValue().get(key));

        authService.logout(user.getId(), "new-jti");
        assertNull(redisTemplate.opsForValue().get(key));
    }

    @Test
    void logoutWithoutTokenReturns1002() throws Exception {
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @Test
    void logoutWithOldTokenDoesNotKillNewSession() throws Exception {
        User user = createUser(uniqueUsername("multi_"), "123456", 1);
        String tokenA = loginToken(user.getUsername(), "123456");
        String tokenB = loginToken(user.getUsername(), "123456");
        String key = AUTH_KEY_PREFIX + user.getId();
        String jtiB = jwtUtil.getJti(jwtUtil.parse(tokenB));

        assertEquals(jtiB, redisTemplate.opsForValue().get(key));

        // 旧 token 在拦截器就被 Redis 白名单拒绝，不会走到删除逻辑
        logout(tokenA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1002));
        assertEquals(jtiB, redisTemplate.opsForValue().get(key));

        logout(tokenB)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        assertNull(redisTemplate.opsForValue().get(key));
    }
}
