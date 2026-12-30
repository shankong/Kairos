package com.kairos.module.activity.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Builder;
import lombok.Data;

import com.kairos.module.activity.entity.SeckillActivity;
import com.kairos.module.product.entity.Product;

/**
 * <p>
 *      管理端活动列表响应，包含关联商品的展示信息。
 * </p>
 *
 * @author shankong
 * @since 2026-12-19
 */
@Data
@Builder
public class ActivityVO {

    private Long id;
    private Long productId;
    private String productName;
    private String imageUrl;
    private BigDecimal seckillPrice;
    private Integer stock;
    private Integer initialStock;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    /** 商品已删除时仍保留活动记录和原商品 ID。 */
    public static ActivityVO from(SeckillActivity activity, Product product) {
        if (activity == null) {
            return null;
        }
        return ActivityVO.builder()
                .id(activity.getId())
                .productId(activity.getProductId())
                .productName(product == null ? null : product.getName())
                .imageUrl(product == null ? null : product.getImageUrl())
                .seckillPrice(activity.getSeckillPrice())
                .stock(activity.getStock())
                .initialStock(activity.getInitialStock())
                .startTime(activity.getStartTime())
                .endTime(activity.getEndTime())
                .status(activity.getStatus())
                .createTime(activity.getCreateTime())
                .build();
    }
}
