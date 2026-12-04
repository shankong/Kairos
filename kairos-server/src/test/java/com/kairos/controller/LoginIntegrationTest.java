package com.kairos.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kairos.entity.User;
import com.kairos.mapper.UserMapper;
import com.kairos.util.JwtUtil;

import io.jsonwebtoken.Claims;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
        "jwt.secret=test-only-jwt-secret-please-change-32bytes",
        "spring.data.redis.database=15"
})
class LoginIntegrationTest {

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
        user.setNickname("登录测试用户");
        user.setPhone("13800138000");
        user.setRole(0);
        user.setStatus(status);
        userMapper.insert(user);
        createdUserIds.add(user.getId());
        return user;
    }

    private String json(String username, String password) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "username", username,
                "password", password
        ));
    }

    @Test
    void loginSuccessReturnsTokenAndWritesWhitelist() throws Exception {
        User user = createUser(uniqueUsername("ok_"), "123456", 1);

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(JSON)
                        .content(json(user.getUsername(), "123456")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andReturn();

        String token = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("token").asText();
        Claims claims = jwtUtil.parse(token);

        assertEquals(user.getId(), jwtUtil.getUserId(claims));
        assertNotNull(jwtUtil.getJti(claims));
        assertEquals(jwtUtil.getJti(claims),
                redisTemplate.opsForValue().get(AUTH_KEY_PREFIX + user.getId()));
    }

    @Test
    void loginWrongPasswordReturns1005() throws Exception {
        User user = createUser(uniqueUsername("bad_"), "123456", 1);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(JSON)
                        .content(json(user.getUsername(), "654321")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1005));
    }

    @Test
    void loginUnknownUserReturns1005() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(JSON)
                        .content(json(uniqueUsername("none_"), "123456")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1005));
    }

    @Test
    void loginDisabledUserReturns1005() throws Exception {
        User user = createUser(uniqueUsername("dis_"), "123456", 0);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(JSON)
                        .content(json(user.getUsername(), "123456")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1005));
    }

    @Test
    void loginBlankFieldsReturns1001() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(JSON)
                        .content(json("", "")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }
}
