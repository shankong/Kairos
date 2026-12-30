package com.kairos.module.payment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

import com.kairos.module.payment.entity.PaymentRecord;

/**
 * <p>
 *      支付流水 Mapper
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
@Mapper
public interface PaymentRecordMapper extends BaseMapper<PaymentRecord> {

}
