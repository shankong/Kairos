package com.kairos.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.jdbc.core.JdbcTemplate;

import com.kairos.module.activity.mapper.SeckillActivityMapper;
import com.kairos.module.order.mapper.SeckillOrderMapper;
import com.kairos.module.payment.mapper.PaymentRecordMapper;
import com.kairos.module.product.mapper.ProductMapper;
import com.kairos.module.user.mapper.UserMapper;

@KairosIntegration
class ModuleWiringIT {
    @Test
    void registersEachModuleMapperOnce(@Autowired ApplicationContext context) {
        for (Class<?> mapper : List.of(UserMapper.class, ProductMapper.class,
                SeckillActivityMapper.class, SeckillOrderMapper.class, PaymentRecordMapper.class)) {
            assertThat(context.getBeanNamesForType(mapper)).as(mapper.getSimpleName()).hasSize(1);
        }
    }

    @Test
    void usesIsolatedServices(@Autowired JdbcTemplate jdbc, @Autowired LettuceConnectionFactory redis,
            @Autowired RedissonClient redisson) {
        assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo("kairos_test");
        assertThat(jdbc.queryForObject("SELECT @@port", Integer.class)).isEqualTo(33316);
        assertThat(redis.getHostName()).isEqualTo("127.0.0.1");
        assertThat(redis.getPort()).isEqualTo(36379);
        assertThat(redis.getDatabase()).isEqualTo(15);
        var server = redisson.getConfig().useSingleServer();
        assertThat(server.getAddress()).isEqualTo("redis://127.0.0.1:36379");
        assertThat(server.getDatabase()).isEqualTo(15);
    }
}
