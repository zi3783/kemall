-- =============================================================================
-- 营销服务业务测试数据（marketing_db）
-- =============================================================================
-- 执行顺序：
--   1. 先执行 iam-service/sql/permission_test_data.sql（租户 9101、店铺 9201/9204、
--      账号 9304/9305/9306/9307/9312/9313 及 marketing 权限码 9750~9767）
--   2. 再执行本脚本（marketing_db）
--
-- 账号与权限预期（marketing 权限码已授予对应角色）：
--   alpha_tenant_admin   (9304, 租户 9101) → 租户/店铺空间 活动 + 优惠券 全部
--   alpha_tenant_operator(9307, 租户 9101) → 仅查询（我会 403 于写接口）
--   alpha_shop_mgr       (9305, 店铺 9201) → 店铺范围全部
--   alpha_shop_reader    (9306, 店铺 9201) → 仅查询
--   beta_tenant_admin    (9309, 租户 9102) → 仅能看到 9102 数据
--   customer_only        (9312)            → C 端领券/试算
--   customer_dual        (9313)            → C 端 + 租户成员
--
-- 数据分布（ID 使用 7000~7999 固定段，便于重复执行）：
--   7101 ACT-TEST-001 店铺满减  ACTIVE   满 200 减 20，全部商品，可叠加
--   7102 ACT-TEST-002 租户满减  ACTIVE   满 100 减 10，全部商品，不可叠加（验证店铺活动优先）
--   7103 ACT-TEST-003 店铺折扣  ACTIVE   v1 9 折已废弃 / v2 8 折生效（验证版本管理）
--   7104 ACT-TEST-004 草稿活动  DRAFT    rule_version=0（验证未发布保存规则）
--   7105 ACT-TEST-005 待开始    PENDING  开始时间在未来（验证试算不命中）
--   7106 ACT-TEST-006 已结束    ENDED    结束时间在过去
--   7501 CP-TEST-001 直减券 10 元    ACTIVE  9201  总量 100 限领 1（领取后 30 天）
--   7502 CP-TEST-002 满减券 30 元    ACTIVE  9201  门槛 200（固定有效期）
--   7503 CP-TEST-003 折扣券 8.5 折   ACTIVE  9201  封顶 50 元（品牌 1 包含）
--   7504 CP-TEST-004 已下架券        PAUSED  9201  （验证不可领取）
--   7505 CP-TEST-005 租户券 5 元     ACTIVE  0     跨店铺可用（验证跨店分摊）
--   7506 CP-TEST-006 已领完券        ACTIVE  9201  issued_count = total_count（验证库存不足）
--   7701 UC-TEST-001 未使用
--   7702 UC-TEST-002 已锁定（locked_order_no = OG-TEST-002）
--   7703 UC-TEST-003 已使用（used_order_no = SO-TEST-003）
--   7704 UC-TEST-004 已过期
--   7705 UC-TEST-005 已撤销
--   7706 UC-TEST-006 未使用（租户券，shop_id=0）
--   7001 MC-TEST-001 PREVIEW  OG-TEST-001（可查询、可 Try）
--   7002 MC-TEST-002 RESERVED OG-TEST-002（已锁定，重复 Try 幂等、其他订单 Try 失败）
-- =============================================================================

-- ============================ 0. 清理旧数据 ============================
DELETE FROM coupon_use_log WHERE id BETWEEN 7900 AND 7999;
DELETE FROM coupon_operation WHERE id BETWEEN 7800 AND 7899;
DELETE FROM promotion_usage WHERE id BETWEEN 7050 AND 7099;
DELETE FROM promotion_calculation WHERE id BETWEEN 7000 AND 7099;
DELETE FROM user_coupon WHERE id BETWEEN 7700 AND 7799;
DELETE FROM coupon_template_scope WHERE id BETWEEN 7600 AND 7699;
DELETE FROM coupon_template WHERE id BETWEEN 7500 AND 7599;
DELETE FROM activity_scope WHERE id BETWEEN 7400 AND 7499;
DELETE FROM activity_rule WHERE id BETWEEN 7300 AND 7399;
DELETE FROM activity_version WHERE id BETWEEN 7200 AND 7299;
DELETE FROM marketing_activity WHERE id BETWEEN 7100 AND 7199;

-- ============================ 1. 活动主表 ============================
INSERT INTO marketing_activity
(id, tenant_id, shop_id, activity_no, activity_name, activity_type, rule_version,
 start_at, end_at, stackable, status, description) VALUES
(7101, 9101, 9201, 'ACT-TEST-001', '测试-店铺满减', 1, 1,
 '2026-01-01 00:00:00.000', '2029-12-31 23:59:59.000', 1, 2, '满200减20，全部商品，可叠加'),
(7102, 9101, 0,    'ACT-TEST-002', '测试-租户满减', 1, 1,
 '2026-01-01 00:00:00.000', '2029-12-31 23:59:59.000', 0, 2, '满100减10，租户级，不可叠加'),
(7103, 9101, 9201, 'ACT-TEST-003', '测试-店铺折扣', 2, 2,
 '2026-01-01 00:00:00.000', '2029-12-31 23:59:59.000', 1, 2, 'v2 八折生效，v1 九折已废弃'),
(7104, 9101, 9201, 'ACT-TEST-004', '测试-草稿活动', 1, 0,
 '2026-01-01 00:00:00.000', '2029-12-31 23:59:59.000', 0, 0, '草稿，用于验证保存规则覆盖'),
(7105, 9101, 9201, 'ACT-TEST-005', '测试-待开始活动', 1, 1,
 '2029-01-01 00:00:00.000', '2029-12-31 23:59:59.000', 1, 1, '未到开始时间，试算不命中'),
(7106, 9101, 9201, 'ACT-TEST-006', '测试-已结束活动', 1, 1,
 '2026-01-01 00:00:00.000', '2026-02-01 00:00:00.000', 1, 4, '已结束，试算不命中');

-- ============================ 2. 活动版本 ============================
INSERT INTO activity_version
(id, tenant_id, shop_id, activity_id, rule_version, status, published_at, published_by, retired_at) VALUES
(7201, 9101, 9201, 7101, 1, 1, '2026-01-01 00:00:00.000', 9304, NULL),
(7202, 9101, 0,    7102, 1, 1, '2026-01-01 00:00:00.000', 9304, NULL),
(7203, 9101, 9201, 7103, 1, 2, '2026-01-01 00:00:00.000', 9304, '2026-03-01 00:00:00.000'),
(7204, 9101, 9201, 7103, 2, 1, '2026-03-01 00:00:00.000', 9304, NULL),
(7205, 9101, 9201, 7105, 1, 1, '2026-01-01 00:00:00.000', 9304, NULL),
(7206, 9101, 9201, 7106, 1, 1, '2026-01-01 00:00:00.000', 9304, NULL);

-- ============================ 3. 活动规则 ============================
INSERT INTO activity_rule
(id, tenant_id, shop_id, activity_id, rule_version, rule_type,
 threshold_amount, discount_amount, discount_rate, max_discount_amount, priority) VALUES
(7301, 9101, 9201, 7101, 1, 1, 20000, 2000, 0, 0, 1),
(7302, 9101, 0,    7102, 1, 1, 10000, 1000, 0, 0, 1),
(7303, 9101, 9201, 7103, 1, 2, 0, 0, 9000, 0, 1),
(7304, 9101, 9201, 7103, 2, 2, 0, 0, 8000, 5000, 1),
(7305, 9101, 9201, 7105, 1, 1, 0, 1000, 0, 0, 1),
(7306, 9101, 9201, 7106, 1, 1, 0, 1000, 0, 0, 1);

-- ============================ 4. 活动适用范围 ============================
INSERT INTO activity_scope
(id, tenant_id, shop_id, activity_id, rule_version, rule_id, scope_type, target_id, include_flag) VALUES
(7401, 9101, 9201, 7101, 1, 7301, 1, 0, 1),
(7402, 9101, 0,    7102, 1, 7302, 1, 0, 1),
(7403, 9101, 9201, 7103, 1, 7303, 1, 0, 1),
(7404, 9101, 9201, 7103, 2, 7304, 3, 9, 1),
(7405, 9101, 9201, 7105, 1, 7305, 1, 0, 1),
(7406, 9101, 9201, 7106, 1, 7306, 1, 0, 1);

-- ============================ 5. 优惠券模板 ============================
INSERT INTO coupon_template
(id, tenant_id, shop_id, template_no, template_name, coupon_type,
 threshold_amount, discount_amount, discount_rate, max_discount_amount,
 total_count, issued_count, per_user_limit,
 receive_start_at, receive_end_at, valid_type, valid_start_at, valid_end_at, valid_days,
 stackable, status, description) VALUES
(7501, 9101, 9201, 'CP-TEST-001', '测试-直减10元券', 1,
 0, 1000, 0, 0, 100, 0, 1,
 '2026-01-01 00:00:00.000', '2029-12-31 23:59:59.000', 2, NULL, NULL, 30,
 1, 1, '无门槛直减，可叠加，领取后30天有效'),
(7502, 9101, 9201, 'CP-TEST-002', '测试-满200减30券', 2,
 20000, 3000, 0, 0, 50, 0, 2,
 '2026-01-01 00:00:00.000', '2029-12-31 23:59:59.000', 1,
 '2026-01-01 00:00:00.000', '2029-12-31 23:59:59.000', NULL,
 1, 1, '满200减30，固定有效期'),
(7503, 9101, 9201, 'CP-TEST-003', '测试-85折券', 3,
 0, 0, 8500, 5000, 50, 0, 1,
 '2026-01-01 00:00:00.000', '2029-12-31 23:59:59.000', 2, NULL, NULL, 15,
 0, 1, '85折，封顶50元，仅品牌1'),
(7504, 9101, 9201, 'CP-TEST-004', '测试-已下架券', 1,
 0, 500, 0, 0, 10, 0, 1,
 '2026-01-01 00:00:00.000', '2029-12-31 23:59:59.000', 2, NULL, NULL, 7,
 0, 2, '已下架，不可领取'),
(7505, 9101, 0,    'CP-TEST-005', '测试-租户券5元', 1,
 0, 500, 0, 0, 200, 0, 3,
 '2026-01-01 00:00:00.000', '2029-12-31 23:59:59.000', 2, NULL, NULL, 30,
 1, 1, '租户级券，跨店铺可用'),
(7506, 9101, 9201, 'CP-TEST-006', '测试-已领完券', 1,
 0, 800, 0, 0, 5, 5, 1,
 '2026-01-01 00:00:00.000', '2029-12-31 23:59:59.000', 2, NULL, NULL, 30,
 0, 1, '库存已耗尽，用于验证领取失败');

-- ============================ 6. 优惠券适用范围 ============================
INSERT INTO coupon_template_scope
(id, tenant_id, shop_id, template_id, scope_type, target_id, include_flag) VALUES
(7601, 9101, 9201, 7501, 1, 0, 1),
(7602, 9101, 9201, 7502, 1, 0, 1),
(7603, 9101, 9201, 7503, 4, 1, 1),
(7604, 9101, 9201, 7504, 1, 0, 1),
(7605, 9101, 0,    7505, 1, 0, 1),
(7606, 9101, 9201, 7506, 1, 0, 1);

-- ============================ 7. 用户优惠券 ============================
-- user_id 取 sys_user.id（与账号服务一致）；customer_only=9312，customer_dual=9313
INSERT INTO user_coupon
(id, tenant_id, shop_id, template_id, user_id, coupon_code, receive_type, source_no,
 receive_request_id, status, received_at, valid_start_at, valid_end_at,
 locked_order_no, locked_at, lock_expired_at, used_order_no, used_at, revoked_at, revoke_reason) VALUES
(7701, 9101, 9201, 7501, 9312, 'UC-TEST-001', 1, NULL, 'REQ-TEST-001', 0,
 '2026-01-10 10:00:00.000', '2026-01-10 10:00:00.000', '2029-12-31 23:59:59.000',
 NULL, NULL, NULL, NULL, NULL, NULL, NULL),
(7702, 9101, 9201, 7502, 9312, 'UC-TEST-002', 1, NULL, 'REQ-TEST-002', 1,
 '2026-01-10 10:00:00.000', '2026-01-10 10:00:00.000', '2029-12-31 23:59:59.000',
 'OG-TEST-002', '2026-01-11 09:00:00.000', '2026-01-11 09:30:00.000', NULL, NULL, NULL, NULL),
(7703, 9101, 9201, 7502, 9312, 'UC-TEST-003', 1, NULL, 'REQ-TEST-003', 2,
 '2026-01-05 10:00:00.000', '2026-01-05 10:00:00.000', '2029-12-31 23:59:59.000',
 NULL, NULL, NULL, 'SO-TEST-003', '2026-01-06 12:00:00.000', NULL, NULL),
(7704, 9101, 9201, 7501, 9312, 'UC-TEST-004', 1, NULL, 'REQ-TEST-004', 3,
 '2026-01-01 10:00:00.000', '2026-01-01 10:00:00.000', '2026-01-02 23:59:59.000',
 NULL, NULL, NULL, NULL, NULL, NULL, NULL),
(7705, 9101, 9201, 7501, 9312, 'UC-TEST-005', 1, NULL, 'REQ-TEST-005', 4,
 '2026-01-01 10:00:00.000', '2026-01-01 10:00:00.000', '2029-12-31 23:59:59.000',
 NULL, NULL, NULL, NULL, NULL, '2026-01-20 10:00:00.000', '店铺撤销：违规发放'),
(7706, 9101, 0,    7505, 9313, 'UC-TEST-006', 1, NULL, 'REQ-TEST-006', 0,
 '2026-01-10 10:00:00.000', '2026-01-10 10:00:00.000', '2029-12-31 23:59:59.000',
 NULL, NULL, NULL, NULL, NULL, NULL, NULL);

-- ============================ 8. 优惠券操作记录与审计日志 ============================
INSERT INTO coupon_operation
(id, tenant_id, coupon_id, operation_type, idempotency_key, request_hash, order_no,
 operator_type, operator_id, status, processing_started_at, completed_at) VALUES
(7801, 9101, 7702, 1, 'TCC-TEST-XID-001:7702',
 REPEAT('a', 64),
 'OG-TEST-002', 3, NULL, 1, '2026-01-11 09:00:00.000', '2026-01-11 09:00:00.000');

INSERT INTO coupon_use_log
(id, tenant_id, coupon_id, operation_id, order_no, action_type,
 before_status, after_status, operator_type, operator_id, remark) VALUES
(7901, 9101, 7702, 7801, 'OG-TEST-002', 1, 0, 1, 3, NULL, '订单锁定优惠券');

-- ============================ 9. 营销计算快照 ============================
-- 7001 PREVIEW：订单组 OG-TEST-001，子订单 SO-TEST-001（店铺 9201）
--   原价 30000（12000+18000），命中 ACT-TEST-001 满200减20 → 活动优惠 2000，应付 28000
INSERT INTO promotion_calculation
(id, tenant_id, order_group_no, calculation_no, calculation_status,
 original_amount, promotion_discount, coupon_discount, total_discount, payable_amount,
 calculation_snapshot, expired_at, confirmed_at) VALUES
(7001, 9101, 'OG-TEST-001', 'MC-TEST-001', 0,
 30000, 2000, 0, 2000, 28000,
 '{"input":{"orderGroupNo":"OG-TEST-001","userId":9312,"subOrders":[{"orderNo":"SO-TEST-001","shopId":9201,"items":[{"lineNo":1,"skuId":1001,"categoryId":9,"brandId":1,"quantity":1,"unitPrice":12000,"lineAmount":12000},{"lineNo":2,"skuId":1002,"categoryId":9,"brandId":1,"quantity":1,"unitPrice":18000,"lineAmount":18000}]}],"couponCodes":[]},"activity":{"activityId":7101,"activityNo":"ACT-TEST-001","ruleId":7301,"ruleVersion":1,"ruleType":1,"thresholdAmount":20000,"discountAmount":2000},"coupon":null,"stacked":false,"subOrders":[{"orderNo":"SO-TEST-001","shopId":9201,"originalAmount":30000,"activityDiscount":2000,"couponDiscount":0,"lines":[{"lineNo":1,"skuId":1001,"originalAmount":12000,"activityDiscount":800,"couponDiscount":0},{"lineNo":2,"skuId":1002,"originalAmount":18000,"activityDiscount":1200,"couponDiscount":0}],"usages":[{"promotionType":1,"promotionId":7101,"ruleVersion":1,"usageGroupNo":"UG-TEST-001","discountAmount":2000}]}],"totals":{"originalAmount":30000,"promotionDiscount":2000,"couponDiscount":0,"totalDiscount":2000,"payableAmount":28000}}',
 '2029-12-31 23:59:59.000', NULL),
-- 7002 RESERVED：订单组 OG-TEST-002，使用券 UC-TEST-002（满200减30）
(7002, 9101, 'OG-TEST-002', 'MC-TEST-002', 1,
 25000, 0, 3000, 3000, 22000,
 '{"input":{"orderGroupNo":"OG-TEST-002","userId":9312,"subOrders":[{"orderNo":"SO-TEST-002","shopId":9201,"items":[{"lineNo":1,"skuId":1003,"categoryId":9,"brandId":1,"quantity":1,"unitPrice":25000,"lineAmount":25000}]}],"couponCodes":["UC-TEST-002"]},"activity":null,"coupon":{"couponId":7702,"couponCode":"UC-TEST-002","templateId":7502,"couponType":2,"thresholdAmount":20000,"discountAmount":3000},"stacked":false,"subOrders":[{"orderNo":"SO-TEST-002","shopId":9201,"originalAmount":25000,"activityDiscount":0,"couponDiscount":3000,"lines":[{"lineNo":1,"skuId":1003,"originalAmount":25000,"activityDiscount":0,"couponDiscount":3000}],"usages":[{"promotionType":2,"promotionId":7702,"ruleVersion":null,"usageGroupNo":"UG-TEST-002","discountAmount":3000}]}],"totals":{"originalAmount":25000,"promotionDiscount":0,"couponDiscount":3000,"totalDiscount":3000,"payableAmount":22000}}',
 '2029-12-31 23:59:59.000', NULL);

-- ============================ 10. 权益使用记录 ============================
INSERT INTO promotion_usage
(id, tenant_id, shop_id, usage_group_no, order_no, order_group_no,
 promotion_type, promotion_id, rule_version, discount_amount, status,
 locked_at, confirmed_at, released_at) VALUES
-- 已锁定（对应 7702 券锁定、7002 快照 RESERVED）
(7051, 9101, 9201, 'UG-TEST-002', 'SO-TEST-002', 'OG-TEST-002', 2, 7702, NULL, 3000, 1,
 '2026-01-11 09:00:00.000', NULL, NULL),
-- 已确认（对应 7703 券已使用）
(7052, 9101, 9201, 'UG-TEST-003', 'SO-TEST-003', 'OG-TEST-003', 2, 7703, NULL, 3000, 2,
 '2026-01-06 11:00:00.000', '2026-01-06 12:00:00.000', NULL),
-- 已释放（活动权益，订单取消场景）
(7053, 9101, 9201, 'UG-TEST-004', 'SO-TEST-004', 'OG-TEST-004', 1, 7101, 1, 2000, 3,
 '2026-01-08 10:00:00.000', NULL, '2026-01-08 10:30:00.000');

-- ============================ 11. 自检 ============================
-- 期望：活动 6 / 版本 6 / 规则 6 / 范围 6 / 模板 6 / 模板范围 6
--       用户券 6 / 操作 1 / 日志 1 / 计算快照 2 / 使用记录 3
SELECT 'marketing_activity' AS table_name, COUNT(*) AS total FROM marketing_activity WHERE id BETWEEN 7100 AND 7199
UNION ALL SELECT 'activity_version', COUNT(*) FROM activity_version WHERE id BETWEEN 7200 AND 7299
UNION ALL SELECT 'activity_rule', COUNT(*) FROM activity_rule WHERE id BETWEEN 7300 AND 7399
UNION ALL SELECT 'activity_scope', COUNT(*) FROM activity_scope WHERE id BETWEEN 7400 AND 7499
UNION ALL SELECT 'coupon_template', COUNT(*) FROM coupon_template WHERE id BETWEEN 7500 AND 7599
UNION ALL SELECT 'coupon_template_scope', COUNT(*) FROM coupon_template_scope WHERE id BETWEEN 7600 AND 7699
UNION ALL SELECT 'user_coupon', COUNT(*) FROM user_coupon WHERE id BETWEEN 7700 AND 7799
UNION ALL SELECT 'coupon_operation', COUNT(*) FROM coupon_operation WHERE id BETWEEN 7800 AND 7899
UNION ALL SELECT 'coupon_use_log', COUNT(*) FROM coupon_use_log WHERE id BETWEEN 7900 AND 7999
UNION ALL SELECT 'promotion_calculation', COUNT(*) FROM promotion_calculation WHERE id BETWEEN 7000 AND 7099
UNION ALL SELECT 'promotion_usage', COUNT(*) FROM promotion_usage WHERE id BETWEEN 7050 AND 7099;
