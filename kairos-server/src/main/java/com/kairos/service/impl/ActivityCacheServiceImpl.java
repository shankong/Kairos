package com.kairos.service.impl;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.kairos.entity.Product;
import com.kairos.entity.SeckillActivity;
import com.kairos.service.ActivityCacheService;

import jakarta.annotation.Resource;

@Service
public class ActivityCacheServiceImpl implements ActivityCacheService {
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    private final String REDIS_KEY = "seckill:";

    @Override
    public void preheat(SeckillActivity activity, Product product, String publishBatch) {
        long activityId = activity.getId();
        String sockillActivity = REDIS_KEY + "activity:" + activityId;
        String stock = REDIS_KEY + "stock:" + activityId;

        ZoneId zone = ZoneId.of("Asia/Shanghai");
        Map<String, String> activityMap = new HashMap<>();
        activityMap.put("productId", activity.getProductId().toString());
        activityMap.put("productName", product.getName());
        activityMap.put("imageUrl", Objects.toString(product.getImageUrl(), ""));
        activityMap.put("seckillPrice", activity.getSeckillPrice().toPlainString());
        activityMap.put("startTime", String.valueOf(activity.getStartTime().atZone(zone).toInstant().toEpochMilli()));
        activityMap.put("endTime", String.valueOf(activity.getEndTime().atZone(zone).toInstant().toEpochMilli()));
        // 缓存保存发布后的目标状态，事务提交前禁止抢购。
        activityMap.put("status", "1");
        activityMap.put("publishBatch", publishBatch);
        activityMap.put("enabled", "0");

        stringRedisTemplate.opsForHash().putAll(sockillActivity, activityMap);

        // 获取当前时间
        LocalDateTime now = LocalDateTime.now();
        // 计算缓存过期时间
        LocalDateTime expireTime = activity.getEndTime().plusHours(1);
        // 计算剩余存活时间
        Duration ttl = Duration.between(now, expireTime);
        stringRedisTemplate.expire(sockillActivity, ttl);

        stringRedisTemplate.opsForValue().set(stock, String.valueOf(activity.getStock()));
        stringRedisTemplate.expire(stock, ttl);

    }

    @Override
    public void clear(Long activityId) {
        String sockillActivity = REDIS_KEY + "activity:" + activityId;
        String stock = REDIS_KEY + "stock:" + activityId;

        stringRedisTemplate.delete(sockillActivity);
        stringRedisTemplate.delete(stock);
    }

    @Override
    public String getPublishBatch(Long activityId) {
        String sockillActivity = REDIS_KEY + "activity:" + activityId;
        return Objects.toString(stringRedisTemplate.opsForHash().get(sockillActivity, "publishBatch"), "");
    }

    @Override
    public boolean setEnabled(Long activityId, String publishBatch) {
        String sockillActivity = REDIS_KEY + "activity:" + activityId;

        if (!getPublishBatch(activityId).equals(publishBatch)) {
            return false;
        }

        stringRedisTemplate.opsForHash().put(sockillActivity, "enabled", "1");

        return true;
    }
}
