-- =============================================================================
-- 支付服务测试数据（pay_db）
-- =============================================================================
-- 前置：无需其他服务数据；本脚本的 payment.order_id / order_no 与
--       trace-service/sql/trade_test_data.sql 的测试订单 9701~9708 一一对应，
--       便于两侧联合验证「C 端发起支付 → 执行 → 退款」链路。
--
-- 覆盖场景（payment / payment_attempt / refund / refund_attempt）：
--   1. 0 待支付（9601）：C 端首次发起支付（executePayment）
--   2. 3 支付失败（9602）：C 端「重新支付」（repayPayment，新建 attempt#2）
--   3. 2 支付成功（9603）：SKU 部分退款；含 5000 退款处理中预占（refunding_amount）
--   4. 5 部分退款（9604）：已退 9900，剩余可退 10000；再退 10001 → 46027
--   5. 4 已关闭（9605）：退款 → 46026
--   6. 1 处理中（9606）+ attempt 处理中：C 端返回「支付中」，不重复扣款
--   7. 6 全额退款（9607）：再退款 → 46026/46027
--   8. 0 待支付（9608）：对应 Trade 侧 payment_status=8 占位场景（占位在 Trade 侧表达）
--
-- 退款单（与 trade_db.refund_order 9711~9714 对应）：
--   RF-PAY-TEST-0001 → trade 9711 成功
--   RF-PAY-TEST-0002 → trade 9712 处理中（预占 5000）
--   RF-PAY-TEST-0003 → trade 9713 成功（取消全额退款）
--   RF-PAY-TEST-0004 → trade 9714 明确失败（预占已释放）
--
-- 说明：本脚本不预置 idempotency_record / outbox_message，由运行期链路自然写入。
--       重复执行前先按主键区间清理，避免唯一键冲突。
-- =============================================================================

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 0. 清理（幂等重跑）
-- ---------------------------------------------------------------------------
DELETE FROM pay_db.refund_attempt WHERE id BETWEEN 9671 AND 9680;
DELETE FROM pay_db.refund WHERE id BETWEEN 9661 AND 9670;
DELETE FROM pay_db.payment_attempt WHERE id BETWEEN 9651 AND 9660;
DELETE FROM pay_db.payment WHERE id BETWEEN 9601 AND 9610;

-- ---------------------------------------------------------------------------
-- 1. 支付单（payment）
-- ---------------------------------------------------------------------------
INSERT INTO pay_db.payment
(id, tenant_id, payment_no, order_id, order_no, payment_method, currency, amount,
 paid_amount, refunding_amount, refunded_amount, status, paid_at, closed_at, remark, version)
VALUES
-- 9701 待支付：C 端首次发起支付
(9601, 9101, 'PAY-TEST-0001', 9701, 'ORDER-TEST-9701', 'STUB', 'TWD', 19900,
 0, 0, 0, 0, NULL, NULL, '测试：待支付', 0),
-- 9702 支付失败：重新支付入口
(9602, 9101, 'PAY-TEST-0002', 9702, 'ORDER-TEST-9702', 'STUB', 'TWD', 19900,
 0, 0, 0, 3, NULL, NULL, '测试：支付失败', 0),
-- 9703 支付成功：SKU 部分退款 + 退款处理中预占 5000
(9603, 9101, 'PAY-TEST-0003', 9703, 'ORDER-TEST-9703', 'STUB', 'TWD', 19900,
 19900, 5000, 0, 2, '2026-01-01 10:00:00.000', NULL, '测试：支付成功，含退款处理中预占', 0),
-- 9704 部分退款：已退 9900
(9604, 9101, 'PAY-TEST-0004', 9704, 'ORDER-TEST-9704', 'STUB', 'TWD', 19900,
 19900, 0, 9900, 5, '2026-01-01 11:00:00.000', NULL, '测试：部分退款', 0),
-- 9705 已关闭：退款拒绝
(9605, 9101, 'PAY-TEST-0005', 9705, 'ORDER-TEST-9705', 'STUB', 'TWD', 19900,
 0, 0, 0, 4, NULL, '2026-01-01 12:00:00.000', '测试：已关闭', 0),
-- 9706 处理中：C 端返回支付中
(9606, 9101, 'PAY-TEST-0006', 9706, 'ORDER-TEST-9706', 'STUB', 'TWD', 19900,
 0, 0, 0, 1, NULL, NULL, '测试：支付处理中', 0),
-- 9707 全额退款
(9607, 9101, 'PAY-TEST-0007', 9707, 'ORDER-TEST-9707', 'STUB', 'TWD', 19900,
 19900, 0, 19900, 6, '2026-01-01 13:00:00.000', NULL, '测试：全额退款', 0),
-- 9708 待支付：对应 Trade 占位（payment_status=8）场景
(9608, 9101, 'PAY-TEST-0008', 9708, 'ORDER-TEST-9708', 'STUB', 'TWD', 19900,
 0, 0, 0, 0, NULL, NULL, '测试：Trade 侧支付单创建中占位', 0);

-- ---------------------------------------------------------------------------
-- 2. 支付执行尝试（payment_attempt）
-- ---------------------------------------------------------------------------
INSERT INTO pay_db.payment_attempt
(id, tenant_id, payment_id, payment_no, attempt_no, provider_type, provider_account_ref,
 request_no, provider_transaction_no, amount, status, request_at, finished_at,
 error_code, error_message, request_snapshot, response_snapshot)
VALUES
(9651, 9101, 9601, 'PAY-TEST-0001', 1, 'STUB', NULL,
 'PAY-TEST-0001-1', NULL, 19900, 0, NULL, NULL, NULL, NULL, NULL, NULL),
(9652, 9101, 9602, 'PAY-TEST-0002', 1, 'STUB', NULL,
 'PAY-TEST-0002-1', NULL, 19900, 3, '2026-01-01 09:00:00.000', '2026-01-01 09:00:01.000',
 'STUB_PAY_FAILED', '桩通道配置返回失败', NULL,
 '{"providerType":"STUB","errorClass":"stub","errorMessage":"simulated failure"}'),
(9653, 9101, 9603, 'PAY-TEST-0003', 1, 'STUB', NULL,
 'PAY-TEST-0003-1', 'STUB-TXN-PAY-TEST-0003-1', 19900, 2,
 '2026-01-01 10:00:00.000', '2026-01-01 10:00:00.500', NULL, NULL, NULL, NULL),
(9654, 9101, 9604, 'PAY-TEST-0004', 1, 'STUB', NULL,
 'PAY-TEST-0004-1', 'STUB-TXN-PAY-TEST-0004-1', 19900, 2,
 '2026-01-01 11:00:00.000', '2026-01-01 11:00:00.500', NULL, NULL, NULL, NULL),
(9655, 9101, 9605, 'PAY-TEST-0005', 1, 'STUB', NULL,
 'PAY-TEST-0005-1', NULL, 19900, 3,
 '2026-01-01 12:00:00.000', '2026-01-01 12:00:00.500', 'STUB_PAY_FAILED', '订单超时关单',
 NULL, NULL),
(9656, 9101, 9606, 'PAY-TEST-0006', 1, 'STUB', NULL,
 'PAY-TEST-0006-1', NULL, 19900, 1,
 '2026-01-01 09:30:00.000', NULL, NULL, NULL,
 '{"refundNo":null,"paymentNo":"PAY-TEST-0006","attemptNo":1}', NULL),
(9657, 9101, 9607, 'PAY-TEST-0007', 1, 'STUB', NULL,
 'PAY-TEST-0007-1', 'STUB-TXN-PAY-TEST-0007-1', 19900, 2,
 '2026-01-01 13:00:00.000', '2026-01-01 13:00:00.500', NULL, NULL, NULL, NULL),
(9658, 9101, 9608, 'PAY-TEST-0008', 1, 'STUB', NULL,
 'PAY-TEST-0008-1', NULL, 19900, 0, NULL, NULL, NULL, NULL, NULL, NULL);

-- ---------------------------------------------------------------------------
-- 3. 退款单（refund）
-- ---------------------------------------------------------------------------
INSERT INTO pay_db.refund
(id, tenant_id, refund_no, trade_refund_order_id, trade_refund_no, payment_id, payment_no,
 currency, refund_amount, status, success_at, remark, version)
VALUES
-- 9711 成功：9604 已退 9900
(9661, 9101, 'RF-PAY-TEST-0001', 9711, 'RF-TEST-0001', 9604, 'PAY-TEST-0004',
 'TWD', 9900, 2, '2026-01-02 10:00:00.000', '测试：退款成功', 0),
-- 9712 处理中：9603 预占 5000
(9662, 9101, 'RF-PAY-TEST-0002', 9712, 'RF-TEST-0002', 9603, 'PAY-TEST-0003',
 'TWD', 5000, 1, NULL, '测试：退款处理中（预占保持）', 0),
-- 9713 成功：9607 取消全额退款
(9663, 9101, 'RF-PAY-TEST-0003', 9713, 'RF-TEST-0003', 9607, 'PAY-TEST-0007',
 'TWD', 19900, 2, '2026-01-02 11:00:00.000', '测试：取消订单全额退款', 0),
-- 9714 明确失败：预占已释放
(9664, 9101, 'RF-PAY-TEST-0004', 9714, 'RF-TEST-0004', 9603, 'PAY-TEST-0003',
 'TWD', 9900, 3, NULL, '测试：退款明确失败（预占已释放）', 0);

-- ---------------------------------------------------------------------------
-- 4. 退款执行尝试（refund_attempt）
-- ---------------------------------------------------------------------------
INSERT INTO pay_db.refund_attempt
(id, tenant_id, refund_id, refund_no, attempt_no, provider_type, provider_account_ref,
 request_no, provider_transaction_no, amount, status, request_at, finished_at,
 error_code, error_message, request_snapshot, response_snapshot)
VALUES
(9671, 9101, 9661, 'RF-PAY-TEST-0001', 1, 'STUB', NULL,
 'RF-PAY-TEST-0001-1', 'STUB-RF-RF-PAY-TEST-0001-1', 9900, 2,
 '2026-01-02 10:00:00.000', '2026-01-02 10:00:00.400', NULL, NULL, NULL, NULL),
(9672, 9101, 9662, 'RF-PAY-TEST-0002', 1, 'STUB', NULL,
 'RF-PAY-TEST-0002-1', NULL, 5000, 1,
 '2026-01-02 09:00:00.000', NULL, NULL, NULL,
 '{"refundNo":"RF-PAY-TEST-0002","attemptNo":1,"amount":5000}', NULL),
(9673, 9101, 9663, 'RF-PAY-TEST-0003', 1, 'STUB', NULL,
 'RF-PAY-TEST-0003-1', 'STUB-RF-RF-PAY-TEST-0003-1', 19900, 2,
 '2026-01-02 11:00:00.000', '2026-01-02 11:00:00.500', NULL, NULL, NULL, NULL),
(9674, 9101, 9664, 'RF-PAY-TEST-0004', 1, 'STUB', NULL,
 'RF-PAY-TEST-0004-1', NULL, 9900, 3,
 '2026-01-02 12:00:00.000', '2026-01-02 12:00:00.300',
 'STUB_REFUND_FAILED', '桩通道配置返回退款失败', NULL,
 '{"providerType":"STUB","errorClass":"stub","errorMessage":"simulated refund failure"}');

-- ---------------------------------------------------------------------------
-- 5. 验证
-- ---------------------------------------------------------------------------
SELECT 'payment' AS tbl, COUNT(*) AS cnt FROM pay_db.payment WHERE id BETWEEN 9601 AND 9610
UNION ALL SELECT 'payment_attempt', COUNT(*) FROM pay_db.payment_attempt WHERE id BETWEEN 9651 AND 9660
UNION ALL SELECT 'refund', COUNT(*) FROM pay_db.refund WHERE id BETWEEN 9661 AND 9670
UNION ALL SELECT 'refund_attempt', COUNT(*) FROM pay_db.refund_attempt WHERE id BETWEEN 9671 AND 9680;
