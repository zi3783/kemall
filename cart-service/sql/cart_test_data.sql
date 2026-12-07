-- =============================================================================
-- 购物车服务测试数据（cart_db）
-- =============================================================================
-- 前置（按顺序执行）：
--   1. iam-service/sql/permission_test_data.sql
--      （本脚本引用其 consumer 9351/9352 → user 9312/9313、
--        tenant 9101/9102、shop 9201/9204，密码统一 Test@123456）
--   2. product-service/sql/product_test_data.sql
--      （本脚本引用其 SKU 9401/9402/9403/9411/9421~9423、SPU 8601/8603/8605/8606，
--        币种 TWD，以 product_service 插入值为准）
--
-- 覆盖接口（经网关前缀 /api/cart）：
--   POST   /v1/cart                     按需创建/获取购物车
--   GET    /v1/cart                     查询当前购物车
--   PATCH  /v1/cart/status              购物车状态管理
--   DELETE /v1/cart/items               清空购物车
--   GET    /v1/cart/detail              单店铺购物车详情
--   GET    /v1/carts                    跨店铺购物车列表
--   GET    /v1/cart/summary             购物车汇总
--   POST   /v1/cart/checkout/preview    结算预览
--
-- 账号与空间（均为**消费者身份**，密码 Test@123456，详见 IAM 测试数据）：
--   customer_only   (sys_user.id=9312)  纯消费者，无租户/店铺成员身份
--   customer_dual   (sys_user.id=9313)  消费者 + alpha 租户级成员（9101）
--   登录示例：
--     POST /api/iam/v1/auth/login
--     {"account":"customer_only","accountType":"USERNAME",
--      "password":"Test@123456","clientType":"PC_WEB","deviceId":"dev-cart"}
--   购物车接口**仅需登录**，无需切换工作空间（购物车按 tenant_id + shop_id 参数定位，
--   不由当前工作空间决定）。若账号同时具备租户/店铺成员身份（customer_dual），
--   仍以 URL 参数为准。
--
-- 测试矩阵（预期结果）：
--   1. customer_only + tenant=9101 + shop=9201 + currency=TWD
--      ├ GET  /v1/cart              → CartInfo 含 2 条明细（9401 选中、9402 未选中）
--      ├ POST /v1/cart              → 返回同一购物车（幂等）
--      ├ GET  /v1/cart/detail       → CartDetailInfo 含 validItems + invalidItems 分组
--      ├ POST /v1/cart/checkout/preview
--      │                            → CheckoutPreviewInfo，含 1 个分组（9201），
--      │                            │ groupAmount = 19900 分 = ¥199.00
--      │                            │ 9402 未选中、9422 失效均不进入结算
--      └ GET  /v1/carts             → 返回 1 个 ShopCartInfo（shop 9201）
--   2. customer_dual + tenant=9101 + shop=9201 + currency=TWD
--      ├ GET  /v1/cart              → 与 customer_only 不同购物车（userId 隔离）
--      ├ POST /v1/cart/checkout/preview（tenant=9101,shop=9201）
--      │                            → 分组 9201，金额 = 9900 + 11900 = 21800 分
--      └ GET  /v1/carts             → 返回 2 个 ShopCartInfo（shop 9201 + shop 9204）
--   3. customer_dual + tenant=9102 + shop=9204 + currency=TWD
--      ├ GET  /v1/cart              → 贝塔店铺购物车（独立 scope）
--      └ GET  /v1/cart/detail       → 1 条明细
--   4. 结算失效场景（customer_dual / shop 9201）：
--      └ POST /v1/cart/checkout/preview
--          时，9422 已被标记 valid_status=3（SKU 禁用）且 selected=1，
--          但结算逻辑按 valid_status=1 过滤，返回的结算分组只包含 9421/9423，
--          9422 进入 invalidItems，不参与金额计算。
--   5. 购物车状态管理：
--      ├ PATCH /v1/cart/status {status:2} → CartInfo.status=2，后续结算 → 43051（作用域无效）
--      └ PATCH /v1/cart/status {status:1} → 恢复
--   6. 清空购物车：
--      ├ DELETE /v1/cart/items → cart_item 全部逻辑删除，再 GET 购物车仍在（空）
--      └ 重新 POST /v1/cart → 幂等返回同购物车
--   7. 隔离验证：
--      ├ customer_only 访问 tenant=9102 + shop=9204 → POST /v1/cart 仍可创建（购物车无权限拦截，
--      │   只要参数是自己的 userId 就 OK；userId 来自 token，不接受用户传入）
--      ├ 跨店铺 currency 缺失时默认 CNY，但本测试全部显式传 TWD 避开
--      └ 购物车唯一键 = (tenant_id, shop_id, user_id, currency)，
--          同一消费者同一 scope 多次 POST /v1/cart 返回同 CartInfo
--   8. 金额计算：
--      ├ 结算金额只累计 selected=1 AND valid_status=1 的明细
--      ├ price_snapshot 取自 cart_item，结算预览阶段不回源商品（刷新价格是 M6 后续）
--      └ 跨店铺 /v1/cart/summary 只返回分组，不返回全局金额（跨币种相加失真）
-- =============================================================================

USE cart_db;

-- ============================ 0. 清理旧测试数据 ============================
DELETE FROM cart_item WHERE id BETWEEN 4401 AND 4499;
DELETE FROM cart       WHERE id BETWEEN 4301 AND 4399;

-- ============================ 1. customer_only（纯消费者 9312）购物车 ============================
-- scope = (tenant=9101, shop=9201, user=9312, currency=TWD)
-- 关联 product_db 的 SKU 9401 / 9402，均为 SP 8601 启用商品，TWD
-- cart_no 遵循 "C" + IdWorker 格式，本脚本硬编码以稳定可复现
INSERT INTO cart
(id, cart_no, tenant_id, shop_id, user_id, currency, status, version, created_at, updated_at)
VALUES
(4301, 'C-cart-test-4301', 9101, 9201, 9312, 'TWD', 1, 0,
 '2026-12-01 10:00:00', '2026-12-01 10:00:00');

-- 明细：9401 选中有效、9402 未选中有效
INSERT INTO cart_item
(id, tenant_id, shop_id, cart_id, spu_id, sku_id, product_name, sku_name,
 sku_spec_json, main_image, quantity, selected, valid_status, invalid_reason,
 price_snapshot, currency, price_snapshot_at, deleted, created_at, updated_at)
VALUES
(4401, 9101, 9201, 4301, 8601, 9401, '阿尔法测试手机', '阿尔法手机-黑S',
 '{"color":"black","size":"s"}', 'https://cdn.kemall.test/product/8601/main.jpg',
 1, 1, 1, NULL,
 19900, 'TWD', '2026-12-01 10:00:00', 0,
 '2026-12-01 10:00:00', '2026-12-01 10:00:00'),

(4402, 9101, 9201, 4301, 8601, 9402, '阿尔法测试手机', '阿尔法手机-白M',
 '{"color":"white","size":"m"}', 'https://cdn.kemall.test/product/8601/main.jpg',
 2, 0, 1, NULL,
 20900, 'TWD', '2026-12-01 10:00:00', 0,
 '2026-12-01 10:05:00', '2026-12-01 10:05:00');

-- ============================ 2. customer_dual（9313）跨店铺购物车 ============================
-- Cart A: scope = (9101, 9201, 9313, TWD)
INSERT INTO cart
(id, cart_no, tenant_id, shop_id, user_id, currency, status, version, created_at, updated_at)
VALUES
(4302, 'C-cart-test-4302', 9101, 9201, 9313, 'TWD', 1, 0,
 '2026-12-01 11:00:00', '2026-12-01 11:00:00');

-- Cart A 明细：SKU 9421(黑S,启用,选中) + 9423(黑M,启用,选中) + 9422(白M,禁用,选中)
-- 9422 valid_status=3 模拟 SKU 禁用场景，结算时应被过滤
INSERT INTO cart_item
(id, tenant_id, shop_id, cart_id, spu_id, sku_id, product_name, sku_name,
 sku_spec_json, main_image, quantity, selected, valid_status, invalid_reason,
 price_snapshot, currency, price_snapshot_at, deleted, created_at, updated_at)
VALUES
(4411, 9101, 9201, 4302, 8606, 9421, '阿尔法SKU维护商品', 'SKU维护-黑S',
 '{"color":"black","size":"s"}', NULL,
 1, 1, 1, NULL,
 9900, 'TWD', '2026-12-01 11:00:00', 0,
 '2026-12-01 11:00:00', '2026-12-01 11:00:00'),

(4412, 9101, 9201, 4302, 8606, 9422, '阿尔法SKU维护商品', 'SKU维护-白M(禁用)',
 '{"color":"white","size":"m"}', NULL,
 1, 1, 3, 'SKU 当前已禁用',
 11900, 'TWD', '2026-12-01 11:00:00', 0,
 '2026-12-01 11:01:00', '2026-12-01 11:01:00'),

(4413, 9101, 9201, 4302, 8606, 9423, '阿尔法SKU维护商品', 'SKU维护-黑M',
 '{"color":"black","size":"m"}', NULL,
 1, 1, 1, NULL,
 9900, 'TWD', '2026-12-01 11:02:00', 0,
 '2026-12-01 11:02:00', '2026-12-01 11:02:00');

-- Cart B: scope = (9102, 9204, 9313, TWD) — 跨租户验证
INSERT INTO cart
(id, cart_no, tenant_id, shop_id, user_id, currency, status, version, created_at, updated_at)
VALUES
(4303, 'C-cart-test-4303', 9102, 9204, 9313, 'TWD', 1, 0,
 '2026-12-01 12:00:00', '2026-12-01 12:00:00');

INSERT INTO cart_item
(id, tenant_id, shop_id, cart_id, spu_id, sku_id, product_name, sku_name,
 sku_spec_json, main_image, quantity, selected, valid_status, invalid_reason,
 price_snapshot, currency, price_snapshot_at, deleted, created_at, updated_at)
VALUES
(4421, 9102, 9204, 4303, 8602, 9401, '贝塔测试手机', '贝塔SKU-黑S',
 '{"color":"black","size":"s"}', 'https://cdn.kemall.test/product/8602/main.jpg',
 3, 1, 1, NULL,
 19900, 'TWD', '2026-12-01 12:00:00', 0,
 '2026-12-01 12:00:00', '2026-12-01 12:00:00');

-- ============================ 3. customer_only 跨租户购物车 ============================
-- customer_only 没有租户成员身份，购物车依然可以建（购物车 scope 由用户自选 tenantId/shopId 决定）
-- 用 product_db 中 8603 无规格商品 9403 作为明细，测试无规格商品结算
INSERT INTO cart
(id, cart_no, tenant_id, shop_id, user_id, currency, status, version, created_at, updated_at)
VALUES
(4304, 'C-cart-test-4304', 9102, 9204, 9312, 'TWD', 1, 0,
 '2026-12-01 13:00:00', '2026-12-01 13:00:00');

INSERT INTO cart_item
(id, tenant_id, shop_id, cart_id, spu_id, sku_id, product_name, sku_name,
 sku_spec_json, main_image, quantity, selected, valid_status, invalid_reason,
 price_snapshot, currency, price_snapshot_at, deleted, created_at, updated_at)
VALUES
(4431, 9102, 9204, 4304, 8603, 9403, '阿尔法无规格商品', '阿尔法无规格商品',
 '{}', NULL,
 1, 1, 1, NULL,
 9900, 'TWD', '2026-12-01 13:00:00', 0,
 '2026-12-01 13:00:00', '2026-12-01 13:00:00');

-- ============================ 4. 数据自检 ============================
SELECT 'cart'    AS tbl, COUNT(*) AS cnt FROM cart      WHERE id BETWEEN 4301 AND 4399
UNION ALL SELECT 'cart_item', COUNT(*) FROM cart_item WHERE id BETWEEN 4401 AND 4499;

-- 消费者隔离：各 userId 看到自己的购物车
SELECT id, cart_no, tenant_id, shop_id, user_id, currency, status, version
FROM cart
WHERE id BETWEEN 4301 AND 4399
ORDER BY user_id, tenant_id, shop_id;

-- 明细有效性分组预览（customer_dual / shop 9201）
SELECT id, sku_id, quantity, selected, valid_status, invalid_reason, price_snapshot
FROM cart_item
WHERE cart_id = 4302 AND deleted = 0
ORDER BY valid_status, sku_id;
-- 预期：4411(valid=1,selected=1) / 4412(valid=3,selected=1) / 4413(valid=1,selected=1)
--       结算预览应过滤 valid≠1 的 4412，只累计 4411 + 4413 → 9900 + 9900 = 19800 分
