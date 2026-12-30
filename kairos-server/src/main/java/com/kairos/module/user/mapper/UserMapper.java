package com.kairos.module.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.kairos.module.user.entity.User;

/**
 * <p>
 *      用户 Mapper
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
@Mapper
public interface UserMapper extends BaseMapper<User> {

    /**
     * 按用户名查询用户，注册查重和登录共用。
     * username 在 t_user 表上有唯一索引，最多返回一条。
     */
    @Select("SELECT id, username, password, nickname, phone, role, status, create_time, update_time "
            + "FROM t_user WHERE username = #{username} LIMIT 1")
    User selectUserByUsername(@Param("username") String username);
}
