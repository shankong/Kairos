package com.kairos.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.kairos.entity.User;

@Mapper 
public interface UserMapper extends BaseMapper<User> {

}
