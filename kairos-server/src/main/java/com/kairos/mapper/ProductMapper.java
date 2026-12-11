package com.kairos.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kairos.entity.Product;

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
