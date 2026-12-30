package com.kairos.module.product.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * <p>
 * 商品新增 / 编辑请求体
 * 不包含 id、创建时间、更新时间等由服务端控制的字段
 * </p>
 *
 * @author shankong
 * @since 2026-12-09
 */
@Data
public class ProductSaveRequest {

    @NotBlank(message = "商品名称不能为空")
    @Size(max = 100, message = "商品名称最长 100 位")
    private String name;

    @Size(max = 200, message = "副标题最长 200 位")
    private String subtitle;

    @Size(max = 500, message = "图片地址最长 500 位")
    private String imageUrl;

    private String description;

    @NotNull(message = "原价不能为空")
    @DecimalMin(value = "0.00", message = "原价不能小于 0")
    @Digits(integer = 8, fraction = 2, message = "原价格式不正确")
    private BigDecimal originalPrice;

    @NotNull(message = "可用库存不能为空")
    @PositiveOrZero(message = "可用库存必须为非负数")
    private Integer availableStock;

    @Min(value = 0, message = "商品状态不合法")
    @Max(value = 1, message = "商品状态不合法")
    private Integer status = 1;
}
