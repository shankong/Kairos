package com.kairos.module.activity.service.impl;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import jakarta.annotation.Resource;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import com.kairos.module.activity.entity.SeckillActivity;
import com.kairos.module.activity.service.ActivityCacheService;
import com.kairos.module.product.entity.Product;

@Service
public class ActivityCacheServiceImpl implements ActivityCacheService {
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    private final String REDIS_KEY = "seckill:";

    private static final DefaultRedisScript<Long> ENABLE_SCRIPT;
    static {
        ENABLE_SCRIPT = new DefaultRedisScript<>();
        ENABLE_SCRIPT.setLocation(
                new ClassPathResource("lua/enable_activity.lua"));
        ENABLE_SCRIPT.setResultType(Long.class);
    }

    private static final DefaultRedisScript<Long> CLEAR_SCRIPT;
    static {
        CLEAR_SCRIPT = new DefaultRedisScript<>();
        CLEAR_SCRIPT.setLocation(
                new ClassPathResource("lua/clear_activity.lua"));
        CLEAR_SCRIPT.setResultType(Long.class);
    }

    @Override
    public void preheat(SeckillActivity activity, Product product, String publishBatch) {
        long activityId = activity.getId();
        String seckillActivity = REDIS_KEY + "activity:" + activityId;
        String stock = REDIS_KEY + "stock:" + activityId;

        // 1. 组装活动信息，开始和结束时间按北京时间转为毫秒时间戳
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        Map<String, String> activityMap = new HashMap<>();
        activityMap.put("productId", activity.getProductId().toString());
        activityMap.put("productName", product.getName());
        activityMap.put("imageUrl", Objects.toString(product.getImageUrl(), ""));
        activityMap.put("seckillPrice", activity.getSeckillPrice().toPlainString());
        activityMap.put("startTime", String.valueOf(activity.getStartTime().atZone(zone).toInstant().toEpochMilli()));
        activityMap.put("endTime", String.valueOf(activity.getEndTime().atZone(zone).toInstant().toEpochMilli()));
        // 2. status 表示发布后的活动状态，事务提交前先将 enabled 设为 0
        activityMap.put("status", "1");
        activityMap.put("publishBatch", publishBatch);
        activityMap.put("enabled", "0");

        stringRedisTemplate.opsForHash().putAll(seckillActivity, activityMap);

        // 3. 活动信息和库存保留到活动结束后 1 小时
        LocalDateTime now = LocalDateTime.now();
        // 计算缓存过期时间
        LocalDateTime expireTime = activity.getEndTime().plusHours(1);
        // 计算剩余存活时间
        Duration ttl = Duration.between(now, expireTime);
        stringRedisTemplate.expire(seckillActivity, ttl);

        // 4. 单独保存活动余量，方便抢购时扣减库存
        stringRedisTemplate.opsForValue().set(stock, String.valueOf(activity.getStock()));
        stringRedisTemplate.expire(stock, ttl);

    }

    @Override
    public void clear(Long activityId) {
        String seckillActivity = REDIS_KEY + "activity:" + activityId;
        String stock = REDIS_KEY + "stock:" + activityId;

        stringRedisTemplate.delete(List.of(seckillActivity, stock));
    }

    @Override
    public boolean clearIfBatchMatches(Long activityId, String publishBatch) {
        String seckillActivity = REDIS_KEY + "activity:" + activityId;
        String stock = REDIS_KEY + "stock:" + activityId;

        Long result = stringRedisTemplate.execute(
                CLEAR_SCRIPT,
                List.of(seckillActivity, stock),
                publishBatch);

        return result != null && result == 1;
    }

    @Override
    public String getPublishBatch(Long activityId) {
        String seckillActivity = REDIS_KEY + "activity:" + activityId;
        return Objects.toString(stringRedisTemplate.opsForHash().get(seckillActivity, "publishBatch"), "");
    }

    @Override
    public boolean setEnabled(Long activityId, String publishBatch) {
        // 1. 拼接活动信息 Key
        String activityKey = REDIS_KEY + "activity:" + activityId;

        // 2. 执行 Lua 脚本
        Long result = stringRedisTemplate.execute(
                ENABLE_SCRIPT,
                List.of(activityKey),
                publishBatch);

        // 3. 判断是否启用成功
        return result != null && result == 1;
    }
}
