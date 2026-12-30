package com.kairos.module.activity.controller;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.kairos.common.result.PageQuery;
import com.kairos.common.result.PageResult;
import com.kairos.common.result.Result;
import com.kairos.module.activity.dto.ActivitySaveRequest;
import com.kairos.module.activity.service.ActivityService;
import com.kairos.module.activity.vo.ActivityVO;

/**
 * <p>
 * 管理端活动接口
 * 提供活动分页查询、草稿创建与编辑、发布和下架，需要管理员权限
 * </p>
 *
 * @author shankong
 * @since 2026-12-19
 */
@RestController
@RequestMapping("/api/admin/activities")
public class AdminActivityController {
    @Resource
    private ActivityService activityService;

    /**
     * 活动分页列表
     *
     * @param query     分页查询参数
     * @param productId 商品 ID，可选
     * @param status    活动状态，可选
     * @return 活动分页查询结果
     */
    @GetMapping
    public Result<PageResult<ActivityVO>> page(PageQuery query,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Integer status) {
        PageResult<ActivityVO> pageResult = activityService.page(query, productId, status);
        return Result.ok(pageResult);
    }

    /**
     * 创建活动草稿
     *
     * @param req 新增活动请求体（JSON）
     * @return 新建活动的 ID
     */
    @PostMapping
    public Result<Long> create(@Valid @RequestBody ActivitySaveRequest req) {
        Long result = activityService.create(req);
        return Result.ok(result);
    }

    /**
     * 编辑活动草稿
     *
     * @param id  要编辑的活动 ID
     * @param req 修改后的活动数据
     * @return 统一的 Result
     */
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody ActivitySaveRequest req) {
        activityService.update(id, req);
        return Result.ok();
    }

    /**
     * 发布秒杀活动
     *
     * @param id 要发布的活动 ID
     * @return 统一的 Result
     */
    @PostMapping("/{id}/publish")
    public Result<Void> publish(@PathVariable Long id) {

        activityService.publish(id);

        return Result.ok();
    }

    /**
     * 下架秒杀活动
     *
     * @param id 要下架的活动 ID
     * @return 统一的 Result
     */
    @PostMapping("/{id}/offline")
    public Result<Void> offline(@PathVariable Long id) {

        activityService.offline(id);

        return Result.ok();
    }
}
