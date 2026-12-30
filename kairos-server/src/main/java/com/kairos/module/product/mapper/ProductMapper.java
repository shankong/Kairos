package com.kairos.module.product.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

import com.kairos.module.product.entity.Product;

/**
 * <p>
 *      商品 Mapper
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
@Mapper
public interface ProductMapper extends BaseMapper<Product> {

}
