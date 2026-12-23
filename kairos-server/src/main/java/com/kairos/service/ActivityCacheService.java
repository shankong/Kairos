package com.kairos.service;

import com.kairos.entity.Product;
import com.kairos.entity.SeckillActivity;

public interface ActivityCacheService {

    void preheat(SeckillActivity activity, Product product, String publishBatch);

    void clear(Long activityId);

    String getPublishBatch(Long activityId);

    boolean setEnabled(Long activityId, String publishBatch);
}
