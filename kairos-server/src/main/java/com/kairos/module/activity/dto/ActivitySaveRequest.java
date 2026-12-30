package com.kairos.module.activity.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import com.kairos.common.exception.BusinessException;
import com.kairos.common.result.ResultCode;

/**
 * <p>
 *      新增和编辑活动草稿的请求体，活动状态和初始库存由服务端维护。
 * </p>
 *
 * @author shankong
 * @since 2026-12-19
 * */
@Data
public class ActivitySaveRequest {

    @NotNull(message = "商品 ID 不能为空")
    @Positive(message = "商品 ID 必须大于 0")
    private Long productId;

    @NotNull(message = "秒杀价不能为空")
    @Positive(message = "秒杀价必须大于 0")
    @Digits(integer = 8, fraction = 2, message = "秒杀价最多 8 位整数、2 位小数")
    private BigDecimal seckillPrice;

    @NotNull(message = "活动库存不能为空")
    private Integer stock;

    @NotNull(message = "开始时间不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;

    @NotNull(message = "结束时间不能为空")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

    /** 保存前显式调用，避免时间和库存业务错误被统一映射为参数错误。 */
    public void validateBusinessRules() {
        if (startTime == null || endTime == null || !endTime.isAfter(startTime)) {
            throw new BusinessException(ResultCode.ACTIVITY_TIME_INVALID);
        }
        if (stock == null || stock < 1) {
            throw new BusinessException(ResultCode.ACTIVITY_STOCK_INVALID);
        }
    }
}
