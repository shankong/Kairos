package com.kairos.module.activity.service;

import com.kairos.common.result.PageQuery;
import com.kairos.common.result.PageResult;
import com.kairos.module.activity.dto.ActivitySaveRequest;
import com.kairos.module.activity.vo.ActivityVO;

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
     * 创建活动草稿，暂不占用商品库存
     *
     * @param req 传入的活动数据
     * @return 新创建的活动 ID
     */
    Long create(ActivitySaveRequest req);

    /**
     * 编辑活动草稿，同步修改初始库存和剩余库存
     *
     * @param id  活动 ID
     * @param req 修改后的活动数据
     */
    void update(Long id, ActivitySaveRequest req);

    /**
     * 发布活动，预占商品库存并预热 Redis，事务提交后启用缓存
     *
     * @param activityId 活动 ID
     */
    void publish(Long activityId);

    /**
     * 手动下架已发布的活动，归还剩余库存并清理缓存
     *
     * @param activityId 活动 ID
     */
    void offline(Long activityId);
}
