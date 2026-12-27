-- ============================================================
-- Product Service 增量 DDL（不改主表建库脚本）
-- MySQL 8.0.16+ / InnoDB / utf8mb4_0900_ai_ci
-- ============================================================

USE product_db;

-- ============================================================
-- 秒杀渠道隔离：销售模式
--
-- 1 NORMAL   普通销售（只能走普通下单链路：购物车 → 结算 → 下单）
-- 2 SECKILL  秒杀专供（只能走秒杀链路；普通结算/下单直接拒绝）
--
-- 由商品后台维护；秒杀活动发布时校验目标 SKU 必须为 2。
-- 库存层不区分渠道：正因为两种渠道的商品集合互斥，同一份库存不会被两条链路争抢。
-- ============================================================
ALTER TABLE product_sku
    ADD COLUMN sale_mode TINYINT NOT NULL DEFAULT 1 COMMENT '1普通销售 2秒杀专供' AFTER status;

ALTER TABLE product_sku
    ADD CONSTRAINT chk_sku_sale_mode CHECK (sale_mode IN (1, 2));
