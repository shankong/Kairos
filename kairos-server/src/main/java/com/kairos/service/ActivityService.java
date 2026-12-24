package com.kairos.service;

import com.kairos.common.PageResult;
import com.kairos.dto.ActivitySaveRequest;
import com.kairos.dto.ActivityVO;
import com.kairos.dto.PageQuery;

/**
 * <p>
 * 活动管理服务
 * </p>
 * 
 * @author shankong
 * @since 2026-12-19
 */
public interface ActivityService {
    /**
     * 分页查询活动列表
     * 
     * @param query     分页参数（page、size）
     * @param productId 商品 id
     * @param status    活动状态
     * @return 当前活动列表以及总条数
     */
    PageResult<ActivityVO> page(PageQuery query, Long productId, Integer status);

    /**
     * 创建活动
     *
     * @param req 传入的活动数据
     * @return 新创建的活动 ID
     */
    Long create(ActivitySaveRequest req);

    void update(Long id, ActivitySaveRequest req);

    void publish(Long activityId);

    void offline(Long activityId);
}
