-- ============================================================
-- Kairos（刻时）限时抢购平台 · 数据库初始化脚本
-- 适用：MySQL 8.x
-- 用法：Navicat 连接本地 MySQL → 新建查询窗口 → 执行本脚本
-- 注意：本脚本会 DROP 并重建以下 5 张表，仅用于初始化/重置开发库
-- ============================================================

CREATE DATABASE IF NOT EXISTS `kairos_db`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_general_ci;

USE `kairos_db`;
SET NAMES utf8mb4;

DROP TABLE IF EXISTS `t_payment_record`;
DROP TABLE IF EXISTS `t_seckill_order`;
DROP TABLE IF EXISTS `t_seckill_activity`;
DROP TABLE IF EXISTS `t_product`;
DROP TABLE IF EXISTS `t_user`;

-- ------------------------------------------------------------
-- 1. 用户表
-- ------------------------------------------------------------
CREATE TABLE `t_user` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username`    VARCHAR(50)  NOT NULL                COMMENT '用户名',
  `password`    VARCHAR(100) NOT NULL                COMMENT 'BCrypt 密码',
  `nickname`    VARCHAR(50)  NOT NULL DEFAULT ''     COMMENT '昵称',
  `phone`       VARCHAR(20)  DEFAULT NULL            COMMENT '手机号',
  `role`        TINYINT      NOT NULL DEFAULT 0      COMMENT '0 普通用户，1 管理员',
  `status`      TINYINT      NOT NULL DEFAULT 1      COMMENT '0 禁用，1 正常',
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '用户表';

-- ------------------------------------------------------------
-- 2. 商品表
-- ------------------------------------------------------------
CREATE TABLE `t_product` (
  `id`             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `name`           VARCHAR(100)  NOT NULL                COMMENT '商品名称',
  `subtitle`       VARCHAR(200)  DEFAULT NULL            COMMENT '副标题',
  `image_url`      VARCHAR(500)  DEFAULT NULL            COMMENT '图片外链',
  `description`    TEXT                                  COMMENT '描述',
  `original_price` DECIMAL(10,2) NOT NULL DEFAULT 0.00   COMMENT '原价',
  `available_stock` INT          NOT NULL DEFAULT 0      COMMENT '商品可用库存（未分配给活动）',
  `status`         TINYINT       NOT NULL DEFAULT 1      COMMENT '0 下架，1 上架',
  `create_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_status` (`status`),
  CONSTRAINT `chk_product_available_stock_non_negative` CHECK (`available_stock` >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '商品表';

-- ------------------------------------------------------------
-- 3. 秒杀活动表
-- ------------------------------------------------------------
CREATE TABLE `t_seckill_activity` (
  `id`            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `product_id`    BIGINT        NOT NULL                COMMENT '关联商品 ID',
  `seckill_price` DECIMAL(10,2) NOT NULL                COMMENT '秒杀价',
  `stock`         INT           NOT NULL DEFAULT 0      COMMENT '剩余库存（DB 侧）',
  `initial_stock` INT           NOT NULL DEFAULT 0      COMMENT '初始库存，用于核对',
  `start_time`    DATETIME      NOT NULL                COMMENT '开始时间',
  `end_time`      DATETIME      NOT NULL                COMMENT '结束时间',
  `status`        TINYINT       NOT NULL DEFAULT 0      COMMENT '0 草稿，1 已发布，2 已结束，3 已下架',
  `create_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_status_start` (`status`, `start_time`),
  KEY `idx_product` (`product_id`),
  CONSTRAINT `chk_activity_stock_non_negative` CHECK (`stock` >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '秒杀活动表';

-- ------------------------------------------------------------
-- 4. 秒杀订单表
-- ------------------------------------------------------------
CREATE TABLE `t_seckill_order` (
  `id`           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `order_no`     VARCHAR(32)   NOT NULL                COMMENT '对外订单号：yyyyMMddHHmmssSSS + 6 位随机数',
  `request_id`   VARCHAR(64)   NOT NULL                COMMENT '幂等键：前端生成的 UUID',
  `user_id`      BIGINT        NOT NULL                COMMENT '用户 ID',
  `activity_id`  BIGINT        NOT NULL                COMMENT '活动 ID',
  `product_id`   BIGINT        NOT NULL                COMMENT '商品 ID',
  `product_name` VARCHAR(100)  NOT NULL                COMMENT '商品名快照',
  `amount`       DECIMAL(10,2) NOT NULL                COMMENT '实付金额',
  `status`       TINYINT       NOT NULL DEFAULT 0      COMMENT '0 待支付，1 已支付，2 已关闭',
  `create_time`  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下单时间',
  `update_time`  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `pay_time`     DATETIME      DEFAULT NULL            COMMENT '支付时间',
  `close_time`   DATETIME      DEFAULT NULL            COMMENT '关闭时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_no` (`order_no`),
  UNIQUE KEY `uk_request_id` (`request_id`),
  UNIQUE KEY `uk_user_activity` (`user_id`, `activity_id`),
  KEY `idx_user` (`user_id`, `create_time`),
  KEY `idx_activity` (`activity_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '秒杀订单表';

-- ------------------------------------------------------------
-- 5. 支付流水表
-- ------------------------------------------------------------
CREATE TABLE `t_payment_record` (
  `id`          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `order_no`    VARCHAR(32)   NOT NULL                COMMENT '关联订单号',
  `trade_no`    VARCHAR(64)   NOT NULL                COMMENT '支付宝交易号',
  `user_id`     BIGINT        NOT NULL                COMMENT '用户 ID',
  `amount`      DECIMAL(10,2) NOT NULL                COMMENT '支付金额',
  `status`      TINYINT       NOT NULL DEFAULT 0      COMMENT '0 创建，1 成功',
  `pay_time`    DATETIME      DEFAULT NULL            COMMENT '支付时间',
  `raw_notify`  TEXT                                  COMMENT '原始回调报文（截断保存）',
  `create_time` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_trade_no` (`trade_no`),
  KEY `idx_order_no` (`order_no`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '支付流水表';

-- ------------------------------------------------------------
-- 种子数据
-- ------------------------------------------------------------
-- 开发环境默认管理员：admin
-- 密码见本地记录（仅开发环境使用），首次登录后请修改；生产环境必须替换
INSERT INTO `t_user` (`username`, `password`, `nickname`, `phone`, `role`, `status`)
VALUES ('admin', '$2a$10$wEAmFKsDQOPyIZ8MSn3EjO07FdXAt8jR6ILgTwBs4YmGmtrTb/XoO', '管理员', NULL, 1, 1);

-- 示例商品（可在管理端修改或删除）
INSERT INTO `t_product` (`name`, `subtitle`, `image_url`, `description`, `original_price`, `available_stock`, `status`)
VALUES ('Kairos 限定礼盒', '恰逢其时，限量发售', 'https://placehold.co/600x400?text=Kairos', '用于演示秒杀流程的示例商品，可在管理端修改。', 299.00, 1000, 1);

-- ------------------------------------------------------------
-- 可选：秒杀请求日志表（设计文档 §8.6，非必做）
-- 需要统计/排查时取消注释后执行
-- ------------------------------------------------------------
-- CREATE TABLE `t_seckill_log` (
--   `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
--   `request_id`  VARCHAR(64) NOT NULL                COMMENT '秒杀请求 ID',
--   `user_id`     BIGINT      NOT NULL                COMMENT '用户 ID',
--   `activity_id` BIGINT      NOT NULL                COMMENT '活动 ID',
--   `result`      VARCHAR(32) NOT NULL                COMMENT '结果：SUCCESS / SOLD_OUT / DUPLICATE 等',
--   `cost_ms`     INT         DEFAULT NULL            COMMENT '耗时（毫秒）',
--   `create_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
--   PRIMARY KEY (`id`),
--   KEY `idx_activity` (`activity_id`),
--   KEY `idx_user` (`user_id`)
-- ) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '秒杀请求日志（可选）';
