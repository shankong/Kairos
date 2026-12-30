package com.kairos;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * <p>
 *      Kairos 秒杀系统启动类
 *      负责扫描 Mapper 并启动 Spring Boot 应用
 * </p>
 *
 * @author shankong
 * @since 2026-12-03
 */
@SpringBootApplication
@MapperScan(basePackages = "com.kairos.module", annotationClass = Mapper.class)
public class KairosApplication {

    public static void main(String[] args) {
        // 启动 Spring Boot 应用
        SpringApplication.run(KairosApplication.class, args);
        System.out.println("Kairos系统已经启动了喵~!! ^_^");
    }
}
