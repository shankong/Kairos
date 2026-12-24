package com.kairos.controller;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.kairos.common.PageResult;
import com.kairos.common.Result;
import com.kairos.dto.ActivitySaveRequest;
import com.kairos.dto.ActivityVO;
import com.kairos.dto.PageQuery;
import com.kairos.service.ActivityService;

import jakarta.annotation.Resource;
import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * <p>
 * 管理端活动接口
 * 提供活动的增删改查，需要管理员权限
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

    @PostMapping
    public Result<Long> create(@Valid @RequestBody ActivitySaveRequest req) {
        Long result = activityService.create(req);
        return Result.ok(result);
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @Valid @RequestBody ActivitySaveRequest req) {
        activityService.update(id, req);
        return Result.ok();
    }

    @PostMapping("/{id}/publish")
    public Result<Void> publish(@PathVariable Long id) {

        activityService.publish(id);

        return Result.ok();
    }

    @PostMapping("/{id}/offline")
    public Result<Void> offline(@PathVariable Long id) {

        activityService.offline(id);

        return Result.ok();
    }
}
