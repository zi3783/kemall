-- ============================================================
-- E-commerce SaaS - Account Service Test Data
-- MySQL 8.0.16+ / account_db
--
-- 覆盖场景：
-- 1. 平台账户 / 租户账户 / 店铺账户 / 店铺内用户账户 / 消费者账户
-- 2. 状态：正常 / 冻结 / 已关闭（终态）
-- 3. 余额：可用 + 冻结 + 总额守恒（credit → freeze → credit）
-- 4. 命令幂等：成功 / 处理中超时遗留（可接管）/ 明确失败
-- 5. 手工调整单：待审批
-- 6. Outbox：已投递 / 待投递（到期 / 未到期）/ 投递失败
--
-- 说明：ID 为测试固定值；余额单位为最小货币单位（分）。
-- 重复执行安全：先按依赖顺序清理本脚本写入的数据。
-- ============================================================

USE account_db;

-- ------------------------------------------------------------
-- 0. 清理（子表 → 主表）
-- ------------------------------------------------------------
DELETE FROM account_operation WHERE id IN (830001, 830002, 830003);
DELETE FROM account_ledger WHERE id IN (810001, 810002, 810003);
DELETE FROM account_freeze WHERE id IN (820001);
DELETE FROM account_adjustment WHERE id IN (840001, 840002);
DELETE FROM account_transaction WHERE id IN (800001, 800002, 800003);
DELETE FROM outbox_message WHERE id IN (850001, 850002, 850003, 850004, 850005);
DELETE FROM account WHERE id IN (900001, 900002, 900003, 900004, 900005, 900006);


-- ------------------------------------------------------------
-- 1. 账户
--    900001 消费者余额账户（正常，可用 100000 / 冻结 20000）
--    900002 店铺保证金账户（正常，零余额）
--    900003 店铺余额账户（冻结，可用 5000）
--    900004 租户结算账户（已关闭，终态）
--    900005 平台余额账户（tenant=0 / shop=0 / ownerId=0）
--    900006 租户余额账户（正常，零余额）
-- ------------------------------------------------------------
INSERT INTO account (id, tenant_id, shop_id, account_no, owner_type, owner_id, account_type, currency,
                     status, available_balance, frozen_balance, total_balance, total_income, total_expense,
                     version, opened_at, closed_at, created_at, updated_at)
VALUES (900001, 1001, 0, 'AC900001', 1, 3001, 1, 'CNY',
        1, 100000, 20000, 120000, 120000, 0,
        3, '2026-12-01 10:00:00.000', NULL, '2026-12-01 10:00:00.000', '2026-12-01 10:03:00.000'),
       (900002, 1001, 2001, 'AC900002', 2, 2001, 2, 'CNY',
        1, 0, 0, 0, 0, 0,
        0, '2026-12-01 10:05:00.000', NULL, '2026-12-01 10:05:00.000', '2026-12-01 10:05:00.000'),
       (900003, 1001, 2001, 'AC900003', 2, 2001, 1, 'CNY',
        2, 5000, 0, 5000, 5000, 0,
        1, '2026-12-01 10:06:00.000', NULL, '2026-12-01 10:06:00.000', '2026-12-02 09:00:00.000'),
       (900004, 1001, 0, 'AC900004', 3, 1001, 3, 'CNY',
        3, 0, 0, 0, 0, 0,
        1, '2026-11-20 09:00:00.000', '2026-12-02 09:30:00.000',
        '2026-11-20 09:00:00.000', '2026-12-02 09:30:00.000'),
       (900005, 0, 0, 'AC900005', 4, 0, 1, 'CNY',
        1, 0, 0, 0, 0, 0,
        0, '2026-11-01 00:00:00.000', NULL, '2026-11-01 00:00:00.000', '2026-11-01 00:00:00.000'),
       (900006, 1001, 0, 'AC900006', 3, 1001, 1, 'CNY',
        1, 0, 0, 0, 0, 0,
        0, '2026-12-01 10:10:00.000', NULL, '2026-12-01 10:10:00.000', '2026-12-01 10:10:00.000');


-- ------------------------------------------------------------
-- 2. 交易（消费者账户 900001：入金 → 冻结 → 入金）
-- ------------------------------------------------------------
INSERT INTO account_transaction (id, tenant_id, shop_id, account_id, transaction_no, transaction_type,
                                 amount, currency, business_type, business_no, business_event_no,
                                 business_ref_id, related_transaction_id, status, remark, occurred_at, created_at)
VALUES (800001, 1001, 0, 900001, 'TX800001', 1,
        100000, 'CNY', 'RECHARGE', 'RCH202612010001', 'RCH202612010001-EVT',
        70001, NULL, 1, '首次充值', '2026-12-01 10:01:00.000', '2026-12-01 10:01:00.000'),
       (800002, 1001, 0, 900001, 'TX800002', 3,
        20000, 'CNY', 'ORDER', 'ORD202612010001', 'ORD202612010001-FREEZE',
        70002, NULL, 1, '下单冻结', '2026-12-01 10:02:00.000', '2026-12-01 10:02:00.000'),
       (800003, 1001, 0, 900001, 'TX800003', 1,
        20000, 'CNY', 'REFUND', 'RFD202612010001', 'RFD202612010001-EVT',
        70003, NULL, 1, '售后退款入账', '2026-12-01 10:03:00.000', '2026-12-01 10:03:00.000');


-- ------------------------------------------------------------
-- 3. 冻结记录（对应交易 800002，仍处于冻结中）
-- ------------------------------------------------------------
INSERT INTO account_freeze (id, tenant_id, shop_id, account_id, freeze_no, business_type, business_no,
                            amount, currency, status, freeze_transaction_id, capture_transaction_id,
                            release_transaction_id, expired_at, captured_at, released_at, created_at, updated_at)
VALUES (820001, 1001, 0, 900001, 'FRZ820001', 'ORDER', 'ORD202612010001',
        20000, 'CNY', 1, 800002, NULL,
        NULL, '2026-12-31 23:59:59.000', NULL, NULL, '2026-12-01 10:02:00.000', '2026-12-01 10:02:00.000');


-- ------------------------------------------------------------
-- 4. 账本（不可变；与交易一一对应，余额快照连续）
-- ------------------------------------------------------------
INSERT INTO account_ledger (id, tenant_id, shop_id, account_id, transaction_id, transaction_no, sequence_no,
                            transaction_type, available_delta, frozen_delta, total_delta,
                            available_balance, frozen_balance, total_balance, currency,
                            business_type, business_no, remark, created_at)
VALUES (810001, 1001, 0, 900001, 800001, 'TX800001', 1,
        1, 100000, 0, 100000,
        100000, 0, 100000, 'CNY',
        'RECHARGE', 'RCH202612010001', '首次充值', '2026-12-01 10:01:00.000'),
       (810002, 1001, 0, 900001, 800002, 'TX800002', 1,
        3, -20000, 20000, 0,
        80000, 20000, 100000, 'CNY',
        'ORDER', 'ORD202612010001', '下单冻结', '2026-12-01 10:02:00.000'),
       (810003, 1001, 0, 900001, 800003, 'TX800003', 1,
        1, 20000, 0, 20000,
        100000, 20000, 120000, 'CNY',
        'REFUND', 'RFD202612010001', '售后退款入账', '2026-12-01 10:03:00.000');


-- ------------------------------------------------------------
-- 5. 命令幂等记录
--    830001 成功（对应入金交易 800001）
--    830002 处理中超时遗留（created_at 远早于接管阈值，可被接管）
--    830003 明确失败
-- ------------------------------------------------------------
INSERT INTO account_operation (id, tenant_id, shop_id, account_id, operation_type, idempotency_key,
                               request_hash, status, transaction_id, result_code, result_message,
                               result_payload, created_at, completed_at)
VALUES (830001, 1001, 0, 900001, 1, 'test-recharge-0001',
        'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa', 1, 800001, 'SUCCESS',
        '入金成功', '{"transactionId":800001,"transactionNo":"TX800001","amount":100000,"currency":"CNY"}',
        '2026-12-01 10:01:00.000', '2026-12-01 10:01:00.000'),
       (830002, 1001, 0, 900001, 2, 'test-debit-stale-0001',
        'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb', 0, NULL, NULL,
        NULL, NULL, '2026-12-01 09:00:00.000', NULL),
       (830003, 1001, 0, 900001, 2, 'test-debit-failed-0001',
        'cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc', 2, NULL,
        '53017', '账户可用余额不足', NULL,
        '2026-12-01 10:04:00.000', '2026-12-01 10:04:00.000');


-- ------------------------------------------------------------
-- 6. 手工调整单
--    840001 待审批（可走审批 → 执行）
--    840002 已通过（可直接执行调增 5000，验证 ADJUSTMENT 交易与账本）
-- ------------------------------------------------------------
INSERT INTO account_adjustment (id, tenant_id, shop_id, account_id, adjustment_no, adjustment_type,
                                amount, reason_code, reason_desc, status, applicant_id, approver_id,
                                approval_remark, transaction_id, applied_at, approved_at, executed_at,
                                created_at, updated_at)
VALUES (840001, 1001, 0, 900001, 'ADJ840001', 1,
        5000, 'CS_COMPENSATION', '客服补偿测试', 0, 4001, NULL,
        NULL, NULL, '2026-12-02 10:00:00.000', NULL, NULL,
        '2026-12-02 10:00:00.000', '2026-12-02 10:00:00.000'),
       (840002, 1001, 0, 900001, 'ADJ840002', 1,
        5000, 'ACTIVITY_REWARD', '活动奖励补发', 1, 4001, 5001,
        '情况属实，同意补发', NULL, '2026-12-02 11:00:00.000', '2026-12-02 11:05:00.000', NULL,
        '2026-12-02 11:00:00.000', '2026-12-02 11:05:00.000');


-- ------------------------------------------------------------
-- 7. Outbox
--    850001 开户事件已投递
--    850002 状态变更事件已投递
--    850003 开户事件待投递（已到期）
--    850004 开户事件待投递（未到期，验证扫描跳过）
--    850005 状态变更事件投递失败（超重试上限，待人工重投）
-- ------------------------------------------------------------
INSERT INTO outbox_message (id, tenant_id, shop_id, event_id, aggregate_type, aggregate_id,
                            aggregate_version, event_type, payload, status, retry_count,
                            next_retry_at, last_error, created_at, published_at)
VALUES (850001, 1001, 0, 'ACCOUNT-OPENED:AC900001', 'ACCOUNT', 900001,
        0, 'ACCOUNT_OPENED',
        '{"accountId":900001,"accountNo":"AC900001","tenantId":1001,"shopId":0,"ownerType":1,"ownerId":3001,"accountType":1,"currency":"CNY","status":1,"availableBalance":0,"frozenBalance":0,"totalBalance":0,"version":0,"openedAt":"2026-12-01T10:00:00"}',
        1, 0, NULL, NULL, '2026-12-01 10:00:00.000', '2026-12-01 10:00:00.100'),
       (850002, 1001, 2001, 'ACCOUNT-STATUS-CHANGED:AC900003:1', 'ACCOUNT', 900003,
        1, 'ACCOUNT_STATUS_CHANGED',
        '{"accountId":900003,"accountNo":"AC900003","tenantId":1001,"shopId":2001,"ownerType":2,"ownerId":2001,"accountType":1,"currency":"CNY","status":2,"fromStatus":1,"toStatus":2,"availableBalance":5000,"frozenBalance":0,"totalBalance":5000,"version":1,"operatorId":5001,"occurredAt":"2026-12-02T09:00:00"}',
        1, 0, NULL, NULL, '2026-12-02 09:00:00.000', '2026-12-02 09:00:00.120'),
       (850003, 1001, 0, 'ACCOUNT-OPENED:AC900006', 'ACCOUNT', 900006,
        0, 'ACCOUNT_OPENED',
        '{"accountId":900006,"accountNo":"AC900006","tenantId":1001,"shopId":0,"ownerType":3,"ownerId":1001,"accountType":1,"currency":"CNY","status":1,"availableBalance":0,"frozenBalance":0,"totalBalance":0,"version":0,"openedAt":"2026-12-01T10:10:00"}',
        0, 1, '2026-12-22 00:00:00.000', 'connect timed out', '2026-12-01 10:10:00.000', NULL),
       (850004, 1001, 0, 'ACCOUNT-OPENED:AC900004', 'ACCOUNT', 900004,
        0, 'ACCOUNT_OPENED',
        '{"accountId":900004,"accountNo":"AC900004","tenantId":1001,"shopId":0,"ownerType":3,"ownerId":1001,"accountType":3,"currency":"CNY","status":1,"availableBalance":0,"frozenBalance":0,"totalBalance":0,"version":0,"openedAt":"2026-11-20T09:00:00"}',
        0, 0, '2099-01-01 00:00:00.000', NULL, '2026-11-20 09:00:00.000', NULL),
       (850005, 1001, 2001, 'ACCOUNT-STATUS-CHANGED:AC900002:1', 'ACCOUNT', 900002,
        0, 'ACCOUNT_STATUS_CHANGED',
        '{"accountId":900002,"accountNo":"AC900002","tenantId":1001,"shopId":2001,"ownerType":2,"ownerId":2001,"accountType":2,"currency":"CNY","status":2,"fromStatus":1,"toStatus":2,"availableBalance":0,"frozenBalance":0,"totalBalance":0,"version":1,"operatorId":5001,"occurredAt":"2026-12-02T09:05:00"}',
        2, 8, NULL, 'Topic account-status-changed not found', '2026-12-02 09:05:00.000', NULL);
