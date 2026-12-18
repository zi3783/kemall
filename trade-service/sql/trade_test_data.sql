-- =============================================================================
-- 交易服务测试数据（trade_db）
-- =============================================================================
-- 前置（按顺序执行）：
--   1. iam-service/sql/permission_test_data.sql
--      （引用消费者 9312 customer_only、租户 9101、店铺 9201，密码 Test@123456）
--   2. product-service/sql/product_test_data.sql
--      （引用 SKU 9401 / 9402，币种 TWD）
--   3. pay-service/sql/pay_test_data.sql
--      （payment 9601~9608 与订单 9701~9708 一一对应；refund 9661~9664 与退款单 9711~9714 对应）
--
-- 覆盖接口（经网关前缀 /api/trace）：
--   POST /v1/trace/orders/{orderNo}/pay                  C 端发起支付（首次 / 重新支付 / 处理中 / 创建中）
--   POST /v1/trace/orders/{orderNo}/refund               商品部分退款（含重复请求幂等）
--   POST /v1/trace/orders/{orderNo}/cancel               取消（内部触发全额退款）
--
-- 测试订单矩阵：
--   9701 ORDER-TEST-9701  20 待支付   记录 0 待支付      → 支付首次发起（executePayment）
--   9702 ORDER-TEST-9702  20 待支付   记录 4 失败        → 支付重新发起（repayPayment）
--   9703 ORDER-TEST-9703  30 已支付   记录 2 成功        → SKU 部分退款；refunding 5000 处理中
--   9704 ORDER-TEST-9704  40 履约中   记录 6 部分退款    → 超额退款 → 45052
--   9705 ORDER-TEST-9705  70 已关闭   记录 3 关闭        → 支付/退款均拒绝
--   9706 ORDER-TEST-9706  20 待支付   记录 1 支付中      → 返回「支付中」，不重复扣款
--   9707 ORDER-TEST-9707  60 已取消   记录 7 已退款      → 退款成功示例
--   9708 ORDER-TEST-9708  20 待支付   记录 8 创建中      → 45066「支付单创建中」
--
-- 预期金额（分，币种 TWD）：
--   9701/9702/9705/9706/9708：19900；9703：19900（2×9950）；9704：19900；9707：19900
-- 说明：商品单价为下单时快照值（固定测试值），与 product_db 当前售价无强关联。
-- =============================================================================

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 0. 清理（幂等重跑；先子表后主表）
-- ---------------------------------------------------------------------------
DELETE FROM trade_db.refund_order_item WHERE id BETWEEN 9791 AND 9800;
DELETE FROM trade_db.refund_order WHERE id BETWEEN 9711 AND 9720;
DELETE FROM trade_db.order_payment_record WHERE id BETWEEN 9761 AND 9770;
DELETE FROM trade_db.order_status_log WHERE order_id BETWEEN 9701 AND 9710;
DELETE FROM trade_db.order_operation WHERE order_id BETWEEN 9701 AND 9710;
DELETE FROM trade_db.trade_order_item WHERE id BETWEEN 9751 AND 9760;
DELETE FROM trade_db.trade_order WHERE id BETWEEN 9701 AND 9710;

-- ---------------------------------------------------------------------------
-- 1. 订单主表（trade_order）
-- ---------------------------------------------------------------------------
INSERT INTO trade_db.trade_order
(id, tenant_id, shop_id, user_id, order_group_id, order_no, currency, status, pay_status,
 fulfillment_status, cancel_status, total_amount, discount_amount, payable_amount,
 paid_amount, refunded_amount, refunding_amount, payment_deadline, timeout_event_id,
 timeout_message_status, reservation_id, reservation_status, deducted_at, version, deleted)
VALUES
-- 9701 待支付：C 端首次支付
(9701, 9101, 9201, 9312, NULL, 'ORDER-TEST-9701', 'TWD', 20, 0,
 0, 0, 19900, 0, 19900, 0, 0, 0, '2026-01-01 10:30:00.000', NULL,
 0, 9501, 1, NULL, 0, 0),
-- 9702 待支付：重新支付
(9702, 9101, 9201, 9312, NULL, 'ORDER-TEST-9702', 'TWD', 20, 0,
 0, 0, 19900, 0, 19900, 0, 0, 0, '2026-01-01 10:30:00.000', NULL,
 0, 9502, 1, NULL, 0, 0),
-- 9703 已支付：部分退款（5000 退款处理中）
(9703, 9101, 9201, 9312, NULL, 'ORDER-TEST-9703', 'TWD', 30, 2,
 0, 0, 19900, 0, 19900, 19900, 0, 5000, '2026-01-01 10:30:00.000', NULL,
 0, 9503, 2, '2026-01-01 10:00:00.000', 0, 0),
-- 9704 履约中：部分退款（已退 9900）
(9704, 9101, 9201, 9312, NULL, 'ORDER-TEST-9704', 'TWD', 40, 4,
 1, 0, 19900, 0, 19900, 19900, 9900, 0, '2026-01-01 11:30:00.000', NULL,
 0, 9504, 2, '2026-01-01 11:00:00.000', 0, 0),
-- 9705 已关闭：支付/退款均拒绝
(9705, 9101, 9201, 9312, NULL, 'ORDER-TEST-9705', 'TWD', 70, 0,
 0, 3, 19900, 0, 19900, 0, 0, 0, '2026-01-01 12:30:00.000', NULL,
 1, 9505, 3, NULL, 0, 0),
-- 9706 待支付：支付中
(9706, 9101, 9201, 9312, NULL, 'ORDER-TEST-9706', 'TWD', 20, 0,
 0, 0, 19900, 0, 19900, 0, 0, 0, '2026-01-01 09:45:00.000', NULL,
 0, 9506, 1, NULL, 0, 0),
-- 9707 已取消：全额退款成功
(9707, 9101, 9201, 9312, NULL, 'ORDER-TEST-9707', 'TWD', 60, 5,
 0, 3, 19900, 0, 19900, 19900, 19900, 0, '2026-01-01 13:30:00.000', NULL,
 0, 9507, 3, '2026-01-01 13:00:00.000', 0, 0),
-- 9708 待支付：支付单创建中占位（Trade 侧 payment_status=8）
(9708, 9101, 9201, 9312, NULL, 'ORDER-TEST-9708', 'TWD', 20, 0,
 0, 0, 19900, 0, 19900, 0, 0, 0, '2026-01-01 10:30:00.000', NULL,
 0, 9508, 1, NULL, 0, 0);

-- ---------------------------------------------------------------------------
-- 2. 订单商品明细（trade_order_item）
-- ---------------------------------------------------------------------------
INSERT INTO trade_db.trade_order_item
(id, tenant_id, shop_id, order_id, spu_id, sku_id, product_name, sku_name, sku_spec_json,
 main_image, quantity, refunded_quantity, refunding_quantity, unit_price, original_amount,
 discount_amount, payable_amount, refunded_amount, refunding_amount, deleted)
VALUES
(9751, 9101, 9201, 9701, 8601, 9401, '测试商品-手机', '黑色 128G', NULL,
 NULL, 1, 0, 0, 19900, 19900, 0, 19900, 0, 0, 0),
(9752, 9101, 9201, 9702, 8601, 9401, '测试商品-手机', '黑色 128G', NULL,
 NULL, 1, 0, 0, 19900, 19900, 0, 19900, 0, 0, 0),
(9753, 9101, 9201, 9703, 8601, 9401, '测试商品-手机', '黑色 128G', NULL,
 NULL, 2, 0, 1, 9950, 19900, 0, 19900, 0, 5000, 0),
(9754, 9101, 9201, 9704, 8603, 9402, '测试商品-耳机', '白色', NULL,
 NULL, 1, 1, 0, 19900, 19900, 0, 19900, 9900, 0, 0),
(9755, 9101, 9201, 9705, 8603, 9402, '测试商品-耳机', '白色', NULL,
 NULL, 1, 0, 0, 19900, 19900, 0, 19900, 0, 0, 0),
(9756, 9101, 9201, 9706, 8601, 9401, '测试商品-手机', '黑色 128G', NULL,
 NULL, 1, 0, 0, 19900, 19900, 0, 19900, 0, 0, 0),
(9757, 9101, 9201, 9707, 8601, 9401, '测试商品-手机', '黑色 128G', NULL,
 NULL, 1, 1, 0, 19900, 19900, 0, 19900, 19900, 0, 0),
(9758, 9101, 9201, 9708, 8603, 9402, '测试商品-耳机', '白色', NULL,
 NULL, 1, 0, 0, 19900, 19900, 0, 19900, 0, 0, 0);

-- ---------------------------------------------------------------------------
-- 3. 订单支付关联记录（order_payment_record）
--    0待支付 1支付中 2成功 3关闭 4失败 5退款中 6部分退款 7已退款 8支付单创建中
-- ---------------------------------------------------------------------------
INSERT INTO trade_db.order_payment_record
(id, tenant_id, shop_id, order_id, payment_no, payment_attempt_no, payment_amount,
 paid_amount, refunded_amount, refunding_amount, payment_status, paid_at, deleted)
VALUES
(9761, 9101, 9201, 9701, 'PAY-TEST-0001', 1, 19900, 0, 0, 0, 0, NULL, 0),
(9762, 9101, 9201, 9702, 'PAY-TEST-0002', 1, 19900, 0, 0, 0, 4, NULL, 0),
(9763, 9101, 9201, 9703, 'PAY-TEST-0003', 1, 19900, 19900, 0, 5000, 2, '2026-01-01 10:00:00.000', 0),
(9764, 9101, 9201, 9704, 'PAY-TEST-0004', 1, 19900, 19900, 9900, 0, 6, '2026-01-01 11:00:00.000', 0),
(9765, 9101, 9201, 9705, 'PAY-TEST-0005', 1, 19900, 0, 0, 0, 3, NULL, 0),
(9766, 9101, 9201, 9706, 'PAY-TEST-0006', 1, 19900, 0, 0, 0, 1, NULL, 0),
(9767, 9101, 9201, 9707, 'PAY-TEST-0007', 1, 19900, 19900, 19900, 0, 7, '2026-01-01 13:00:00.000', 0),
(9768, 9101, 9201, 9708, 'PAY-TEST-PENDING-9708', 1, 19900, 0, 0, 0, 8, NULL, 0);

-- ---------------------------------------------------------------------------
-- 4. 退款业务单（refund_order）
--    1商品部分退款 2订单全额退款 3订单取消退款；0申请中 2处理中 3成功 4失败
-- ---------------------------------------------------------------------------
INSERT INTO trade_db.refund_order
(id, tenant_id, shop_id, order_id, order_payment_record_id, refund_no, pay_refund_no,
 user_id, refund_type, refund_amount, currency, status, reason_type, reason,
 request_hash, idempotency_key, applied_at, completed_at, deleted)
VALUES
-- 9711 → Pay RF-PAY-TEST-0001：成功
(9711, 9101, 9201, 9704, 9764, 'RF-TEST-0001', 'RF-PAY-TEST-0001',
 9312, 2, 9900, 'TWD', 3, NULL, '测试：部分退款成功',
 REPEAT('a', 64), 'TEST-REFUND-0001', '2026-01-02 09:59:00.000', '2026-01-02 10:00:00.000', 0),
-- 9712 → Pay RF-PAY-TEST-0002：处理中（pay_refund_no 未回写）
(9712, 9101, 9201, 9703, 9763, 'RF-TEST-0002', NULL,
 9312, 1, 5000, 'TWD', 2, NULL, '测试：退款处理中',
 REPEAT('b', 64), 'TEST-REFUND-0002', '2026-01-02 08:59:00.000', NULL, 0),
-- 9713 → Pay RF-PAY-TEST-0003：取消全额退款成功
(9713, 9101, 9201, 9707, 9767, 'RF-TEST-0003', 'RF-PAY-TEST-0003',
 9312, 3, 19900, 'TWD', 3, 4, '测试：订单取消全额退款',
 REPEAT('c', 64), 'CANCEL-REFUND:TEST-CANCEL-0001', '2026-01-02 10:59:00.000',
 '2026-01-02 11:00:00.000', 0),
-- 9714 → Pay RF-PAY-TEST-0004：明确失败（预占已释放，须以新幂等键重试）
(9714, 9101, 9201, 9703, 9763, 'RF-TEST-0004', 'RF-PAY-TEST-0004',
 9312, 1, 9900, 'TWD', 4, NULL, '测试：退款明确失败',
 REPEAT('d', 64), 'TEST-REFUND-0004', '2026-01-02 11:59:00.000', '2026-01-02 12:00:00.000', 0);

-- ---------------------------------------------------------------------------
-- 5. 退款商品明细（refund_order_item）
-- ---------------------------------------------------------------------------
INSERT INTO trade_db.refund_order_item
(id, tenant_id, shop_id, order_id, refund_order_id, order_item_id, sku_id,
 product_name, sku_name, refund_quantity, unit_price, original_amount, discount_amount, refund_amount)
VALUES
(9791, 9101, 9201, 9704, 9711, 9754, 9402,
 '测试商品-耳机', '白色', 1, 19900, 19900, 10000, 9900),
(9792, 9101, 9201, 9703, 9712, 9753, 9401,
 '测试商品-手机', '黑色 128G', 1, 9950, 9950, 4950, 5000),
(9793, 9101, 9201, 9707, 9713, 9757, 9401,
 '测试商品-手机', '黑色 128G', 1, 19900, 19900, 0, 19900),
(9794, 9101, 9201, 9703, 9714, 9753, 9401,
 '测试商品-手机', '黑色 128G', 2, 9950, 19900, 10000, 9900);

-- ---------------------------------------------------------------------------
-- 6. 验证
-- ---------------------------------------------------------------------------
SELECT 'trade_order' AS tbl, COUNT(*) AS cnt FROM trade_db.trade_order WHERE id BETWEEN 9701 AND 9710
UNION ALL SELECT 'trade_order_item', COUNT(*) FROM trade_db.trade_order_item WHERE id BETWEEN 9751 AND 9760
UNION ALL SELECT 'order_payment_record', COUNT(*) FROM trade_db.order_payment_record WHERE id BETWEEN 9761 AND 9770
UNION ALL SELECT 'refund_order', COUNT(*) FROM trade_db.refund_order WHERE id BETWEEN 9711 AND 9720
UNION ALL SELECT 'refund_order_item', COUNT(*) FROM trade_db.refund_order_item WHERE id BETWEEN 9791 AND 9800;
