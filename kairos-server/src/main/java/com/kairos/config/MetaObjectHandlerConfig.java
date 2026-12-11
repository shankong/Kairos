package com.kairos.config;

import java.time.LocalDateTime;

import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;

/**
 * <p>
 *      MyBatis-Plus 自动填充配置类
 *      用于在 insert 和 update 操作时自动填充 createTime 和 updateTime 字段
 * </p>
 * 
 * MetaObjectHandlerConfig
 * @author shankong
 * @since 2026-12-03
 */
@Component 
public class MetaObjectHandlerConfig implements MetaObjectHandler{

    /**
     * insert 时自动填充 createTime 和 updateTime
     *
     * @param metaObject 元对象
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now();
        this.strictInsertFill(metaObject, "createTime", LocalDateTime.class, now);
        this.strictInsertFill(metaObject, "updateTime", LocalDateTime.class, now);
    }

    /**
     * update 时自动填充 updateTime
     *
     * @param metaObject 元对象
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now();
        this.strictUpdateFill(metaObject, "updateTime", LocalDateTime.class, now);
    }
    
}
