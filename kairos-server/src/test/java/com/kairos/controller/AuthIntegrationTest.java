package com.kairos.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kairos.entity.User;
import com.kairos.mapper.UserMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "jwt.secret=test-secret-for-kairos-jwt-32-bytes-min")
class AuthIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserMapper userMapper;

    private Map<String, Object> validRequest(String username) {
        Map<String, Object> body = new HashMap<>();
        body.put("username", username);
        body.put("password", "123456");
        body.put("confirmPassword", "123456");
        body.put("nickname", "集成测试用户");
        body.put("phone", "13800138000");
        return body;
    }

    private String json(Map<String, Object> body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    private String uniqueUsername(String prefix) {
        return prefix + (System.nanoTime() % 1_000_000);
    }

    @Test
    void registerSuccess() throws Exception {
        String username = uniqueUsername("it_reg_");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(JSON)
                        .content(json(validRequest(username))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").isNumber());

        User user = userMapper.selectUserByUsername(username);
        assertNotNull(user);
        assertEquals(0, user.getRole());
        assertEquals(1, user.getStatus());
        assertEquals("集成测试用户", user.getNickname());
        assertTrue(user.getPassword().startsWith("$2"));
    }

    @Test
    void registerDuplicateUsernameReturns1004() throws Exception {
        String username = uniqueUsername("it_dup_");
        String body = json(validRequest(username));

        mockMvc.perform(post("/api/auth/register").contentType(JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(post("/api/auth/register").contentType(JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1004));
    }

    @Test
    void registerPasswordMismatchReturns1001() throws Exception {
        Map<String, Object> body = validRequest(uniqueUsername("it_pwd_"));
        body.put("confirmPassword", "654321");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(JSON)
                        .content(json(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001))
                .andExpect(jsonPath("$.message").value("两次输入的密码不一致"));
    }

    @Test
    void registerInvalidPhoneReturns1001() throws Exception {
        Map<String, Object> body = validRequest(uniqueUsername("it_phone_"));
        body.put("phone", "123");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(JSON)
                        .content(json(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001))
                .andExpect(jsonPath("$.message").value("手机号格式不正确"));
    }

    @Test
    void registerBlankOptionalFieldsAreNormalized() throws Exception {
        String username = uniqueUsername("it_blank_");
        Map<String, Object> body = validRequest(username);
        body.put("nickname", "   ");
        body.put("phone", "");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(JSON)
                        .content(json(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        User user = userMapper.selectUserByUsername(username);
        assertNotNull(user);
        assertEquals(username, user.getNickname());
        assertNull(user.getPhone());
    }
}
