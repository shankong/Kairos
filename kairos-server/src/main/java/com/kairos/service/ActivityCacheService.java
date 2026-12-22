package com.kairos.service;

import com.kairos.entity.Product;
import com.kairos.entity.SeckillActivity;

public interface ActivityCacheService {

    void preheat(SeckillActivity activity, Product product);

    void clear(Long activityId);
}
