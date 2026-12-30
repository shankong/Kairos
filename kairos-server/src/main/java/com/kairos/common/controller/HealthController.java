package com.kairos.common.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.kairos.common.result.Result;

/**
 * <p>
 *      健康检查接口
 *      用于探活和负载均衡
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
@RestController
@RequestMapping("/api")
public class HealthController {

    /**
     * 健康检查：返回固定 "ok"，表示服务正常
     *
     * @return Result<String> 固定返回 "ok"
     */
    @GetMapping("/health")
    public Result<String> health() {
        return Result.ok("ok");
    }
}
