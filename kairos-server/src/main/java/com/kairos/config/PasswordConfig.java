package com.kairos.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * <p>
 *      密码加密配置：只引入 spring-security-crypto，不启用完整的 Spring Security
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
@Configuration
public class PasswordConfig {

    /**
     * BCrypt 强度默认 10（2^10 次哈希），注册和登录都用这个 Bean
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
