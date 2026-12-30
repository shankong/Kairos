package com.kairos.labs.redis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig(RedisStudyIT.LabConfig.class)
class RedisStudyIT {
    @Configuration(proxyBeanMethods = false)
    static class LabConfig {
        @Bean
        LettuceConnectionFactory connectionFactory() {
            int port = Integer.getInteger("lab.redis.port", -1);
            if (port < 1024 || port > 65535 || port == 6379) {
                throw new IllegalArgumentException("请用 -Dlab.redis.port 指定独立实验实例的非默认端口");
            }
            return new LettuceConnectionFactory("127.0.0.1", port);
        }

        @Bean
        StringRedisTemplate redis(LettuceConnectionFactory factory) {
            return new StringRedisTemplate(factory);
        }
    }

    @Test
    void practiceActivity(@Autowired StringRedisTemplate redis) {
        String prefix = "study:kairos:02:" + UUID.randomUUID() + ":";
        String stock = prefix + "stock:10";
        String info = prefix + "activity:10";
        String bought = prefix + "bought:10";
        Duration ttl = Duration.ofMinutes(5);

        try {
            assertNull(redis.opsForValue().get(stock));
            redis.opsForValue().set(stock, "100", ttl);
            assertEquals("100", redis.opsForValue().get(stock));
            assertEquals(99L, redis.opsForValue().decrement(stock));

            redis.opsForHash().put(info, "productId", "1");
            redis.expire(info, ttl);
            assertEquals("1", redis.opsForHash().get(info, "productId"));

            assertEquals(1L, redis.opsForSet().add(bought, "33"));
            redis.expire(bought, ttl);
            assertEquals(0L, redis.opsForSet().add(bought, "33"));
            assertTrue(Boolean.TRUE.equals(redis.opsForSet().isMember(bought, "33")));
        } finally {
            redis.delete(List.of(stock, info, bought));
        }
    }
}
