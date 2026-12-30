package com.kairos.module.product.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import lombok.Builder;
import lombok.Data;

import com.kairos.module.product.entity.Product;

/**
 * <p>
 * 商品响应 VO
 * 用于管理端商品列表 / 详情展示
 * </p>
 *
 * @author shankong
 * @since 2026-12-09
 */
@Data
@Builder
public class ProductVO {

    private Long id;
    private String name;
    private String subtitle;
    private String imageUrl;
    private String description;
    private BigDecimal originalPrice;
    private Integer availableStock;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public static ProductVO from(Product product) {
        if (product == null) {
            return null;
        }
        return ProductVO.builder()
                .id(product.getId())
                .name(product.getName())
                .subtitle(product.getSubtitle())
                .imageUrl(product.getImageUrl())
                .description(product.getDescription())
                .originalPrice(product.getOriginalPrice())
                .availableStock(product.getAvailableStock())
                .status(product.getStatus())
                .createTime(product.getCreateTime())
                .updateTime(product.getUpdateTime())
                .build();
    }
}
