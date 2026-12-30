package com.kairos.module.activity.service;

import com.kairos.module.activity.entity.SeckillActivity;
import com.kairos.module.product.entity.Product;

/**
 * 活动缓存服务
 */
public interface ActivityCacheService {

    /**
     * 预热活动信息和剩余库存，默认不允许抢购
     *
     * @param activity     秒杀活动
     * @param product      活动关联的商品
     * @param publishBatch 本次发布的批次号
     */
    void preheat(SeckillActivity activity, Product product, String publishBatch);

    /**
     * 批量删除活动信息和库存，缓存已不存在时也视为清理成功
     *
     * @param activityId 活动 ID
     */
    void clear(Long activityId);

    /**
     * 校验发布批次号，匹配后删除活动信息和库存
     *
     * @param activityId   活动 ID
     * @param publishBatch 本次发布的批次号
     * @return 删除成功返回 true，批次不匹配或缓存不存在返回 false
     */
    boolean clearIfBatchMatches(Long activityId, String publishBatch);

    /**
     * 查询 Redis 中的发布批次号
     *
     * @param activityId 活动 ID
     * @return 发布批次号，活动缓存或批次号不存在时返回空字符串
     */
    String getPublishBatch(Long activityId);

    /**
     * 核对发布批次号，匹配后启用活动缓存
     *
     * @param activityId   活动 ID
     * @param publishBatch 本次发布的批次号
     * @return 启用成功返回 true，批次号不匹配或缓存不存在时返回 false
     */
    boolean setEnabled(Long activityId, String publishBatch);
}
