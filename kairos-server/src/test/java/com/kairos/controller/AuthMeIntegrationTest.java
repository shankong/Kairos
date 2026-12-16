package com.kairos.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
        "jwt.secret=logout-test-secret-at-least-32-bytes-long",
        "spring.data.redis.database=15"
})
class AuthMeIntegrationTest {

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
    private StringRedisTemplate redisTemplate;

    private final List<Long> createdUserIds = new ArrayList<>();

    @AfterEach
    void cleanRedisWhitelist() {
        createdUserIds.forEach(userId -> redisTemplate.delete(AUTH_KEY_PREFIX + userId));
    }

    private String uniqueUsername(String prefix) {
        return prefix + (System.nanoTime() % 1_000_000);
    }

    private User createUser(String username, String rawPassword) {
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setNickname("当前用户测试");
        user.setPhone("13800138000");
        user.setRole(0);
        user.setStatus(1);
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

    @Test
    void meWithValidTokenReturnsCurrentUserWithoutPassword() throws Exception {
        User user = createUser(uniqueUsername("me_"), "123456");
        String token = loginToken(user.getUsername(), "123456");

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userId").value(user.getId()))
                .andExpect(jsonPath("$.data.username").value(user.getUsername()))
                .andExpect(jsonPath("$.data.nickname").value("当前用户测试"))
                .andExpect(jsonPath("$.data.role").value(0))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    void meWithoutTokenReturns1002() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1002));
    }

    @Test
    void meAfterLogoutReturns1002() throws Exception {
        User user = createUser(uniqueUsername("meout_"), "123456");
        String token = loginToken(user.getUsername(), "123456");

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1002));
    }
}
