package com.kairos.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kairos.entity.SeckillOrder;

/**
 * <p>
 *      秒杀订单 Mapper
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
@Mapper
public interface SeckillOrderMapper extends BaseMapper<SeckillOrder> {

}
