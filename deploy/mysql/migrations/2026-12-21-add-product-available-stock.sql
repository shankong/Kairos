-- 旧库一次性增量迁移。先备份并暂停库存写入，不要重跑初始化脚本。
-- 现有商品默认 0，核对各商品的期初量、已发布余量和订单后再单独盘点赋值。
-- 新建库已包含该字段，无需执行本迁移。
ALTER TABLE `t_product`
  ADD COLUMN `available_stock` INT NOT NULL DEFAULT 0
    COMMENT '商品可用库存（未分配给活动）' AFTER `original_price`,
  ADD CONSTRAINT `chk_product_available_stock_non_negative` CHECK (`available_stock` >= 0);
