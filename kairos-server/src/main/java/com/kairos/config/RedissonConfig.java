package com.kairos.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.redisson.config.SingleServerConfig;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

@Configuration
public class RedissonConfig {

    // destroyMethod = "shutdown" 让 Spring 在应用关闭时调用客户端的 shutdown() 方法，释放连接和线程资源
    @Bean(destroyMethod = "shutdown")
    public RedissonClient redissonClient(RedisProperties redis) {

        // 创建 Redisson 配置对象
        Config config = new Config();

        // 使用单机模式，复用 Spring Boot 的 Redis 配置
        SingleServerConfig server = config.useSingleServer()
                .setAddress("redis://" + redis.getHost() + ":" + redis.getPort())
                .setDatabase(redis.getDatabase());

        // Redis 设置了密码时才进行配置
        if (StringUtils.hasText(redis.getPassword())) {
            server.setPassword(redis.getPassword());
        }

        // 创建 Redisson 客户端
        return Redisson.create(config);
    }
}
