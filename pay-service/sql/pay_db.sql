-- Pay Service V1 - Provider Abstraction
-- MySQL 8.0.16+
-- Pay is provider-agnostic. Account Service owns balances and ledger entries.
-- payment_method = payer-selected method (e.g. BALANCE, WECHAT_PAY).
-- provider_type = execution adapter (e.g. ACCOUNT, WECHAT, ALIPAY).
-- Amounts use BIGINT in the smallest currency unit. IDs are application-generated.
-- No cross-service foreign keys. DATETIME(3) values are stored in UTC.
-- Pay generates request_no once per attempt; retries reuse the same value.
-- Provider must atomically deduplicate that request number.

CREATE TABLE `payment` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `tenant_id` BIGINT NOT NULL COMMENT '租户ID',
    `payment_no` VARCHAR(64) NOT NULL COMMENT 'Pay支付单号',
    `order_id` BIGINT NOT NULL COMMENT 'Trade订单ID',
    `order_no` VARCHAR(64) NOT NULL COMMENT 'Trade订单号',
    `payment_method` VARCHAR(32) NULL COMMENT '用户选择的支付方式，如BALANCE、WECHAT_PAY',
    `currency` CHAR(3) NOT NULL COMMENT '币种',
    `amount` BIGINT NOT NULL COMMENT '应付金额，最小货币单位',
    `paid_amount` BIGINT NOT NULL DEFAULT 0 COMMENT '成功支付金额',
    `refunding_amount` BIGINT NOT NULL DEFAULT 0 COMMENT '退款处理中占用金额',
    `refunded_amount` BIGINT NOT NULL DEFAULT 0 COMMENT '已成功退款金额',
    `status` TINYINT NOT NULL DEFAULT 0 COMMENT '0待支付 1处理中 2支付成功 3支付失败 4已关闭 5部分退款 6全额退款',
    `paid_at` DATETIME(3) DEFAULT NULL COMMENT '支付成功时间',
    `closed_at` DATETIME(3) DEFAULT NULL COMMENT '关闭时间',
    `remark` VARCHAR(500) DEFAULT NULL COMMENT '备注',
    `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payment_no` (`payment_no`),
    UNIQUE KEY `uk_tenant_order` (`tenant_id`, `order_id`),
    KEY `idx_tenant_status_created` (`tenant_id`, `status`, `created_at`),
    KEY `idx_tenant_method_status` (`tenant_id`, `payment_method`, `status`),
    CONSTRAINT `chk_payment_amount` CHECK (
    `amount` > 0 AND `paid_amount` >= 0 AND `refunding_amount` >= 0
    AND `refunded_amount` >= 0
    AND `refunding_amount` + `refunded_amount` <= `paid_amount`
    )
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付单';

CREATE TABLE `payment_attempt` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `tenant_id` BIGINT NOT NULL COMMENT '租户ID',
    `payment_id` BIGINT NOT NULL COMMENT 'Pay支付单ID',
    `payment_no` VARCHAR(64) NOT NULL COMMENT 'Pay支付单号',
    `attempt_no` INT NOT NULL COMMENT '本支付单内执行序号，从1开始',
    `provider_type` VARCHAR(32) NOT NULL COMMENT '执行提供方类型，如ACCOUNT、WECHAT、ALIPAY',
    `provider_account_ref` VARCHAR(128) DEFAULT NULL COMMENT '提供方账户/配置引用，不透明字符串；不适用时为空',
    `request_no` VARCHAR(64) NOT NULL COMMENT 'Pay生成的执行幂等号，重试时保持不变',
    `provider_transaction_no` VARCHAR(128) DEFAULT NULL COMMENT '提供方返回的交易流水号',
    `amount` BIGINT NOT NULL COMMENT '本次执行金额',
    `status` TINYINT NOT NULL DEFAULT 0 COMMENT '0待执行 1处理中 2成功 3明确失败 4结果未知',
    `request_at` DATETIME(3) DEFAULT NULL COMMENT '发起执行时间',
    `finished_at` DATETIME(3) DEFAULT NULL COMMENT '执行结束时间',
    `error_code` VARCHAR(64) DEFAULT NULL COMMENT '错误码',
    `error_message` VARCHAR(500) DEFAULT NULL COMMENT '错误信息',
    `request_snapshot` JSON DEFAULT NULL COMMENT '请求摘要，禁止保存密钥等敏感信息',
    `response_snapshot` JSON DEFAULT NULL COMMENT '响应摘要，注意脱敏',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payment_attempt_no` (`payment_id`, `attempt_no`),
    UNIQUE KEY `uk_tenant_request_no` (`tenant_id`, `request_no`),
    UNIQUE KEY `uk_provider_transaction` (`tenant_id`, `provider_type`, `provider_transaction_no`),
    KEY `idx_payment_status` (`payment_id`, `status`),
    KEY `idx_provider_account_ref` (`tenant_id`, `provider_type`, `provider_account_ref`)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付执行尝试';

CREATE TABLE `refund` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `tenant_id` BIGINT NOT NULL COMMENT '租户ID',
    `refund_no` VARCHAR(64) NOT NULL COMMENT 'Pay退款单号',
    `trade_refund_order_id` BIGINT NOT NULL COMMENT 'Trade退款单ID',
    `trade_refund_no` VARCHAR(64) NOT NULL COMMENT 'Trade退款单号',
    `payment_id` BIGINT NOT NULL COMMENT '原Pay支付单ID',
    `payment_no` VARCHAR(64) NOT NULL COMMENT '原Pay支付单号',
    `currency` CHAR(3) NOT NULL COMMENT '币种',
    `refund_amount` BIGINT NOT NULL COMMENT '退款金额，最小货币单位',
    `status` TINYINT NOT NULL DEFAULT 0 COMMENT '0待退款 1处理中 2退款成功 3明确失败 4已关闭 5结果未知',
    `success_at` DATETIME(3) DEFAULT NULL COMMENT '退款成功时间',
    `remark` VARCHAR(500) DEFAULT NULL COMMENT '备注',
    `version` INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_refund_no` (`refund_no`),
    UNIQUE KEY `uk_tenant_trade_refund_order` (`tenant_id`, `trade_refund_order_id`),
    KEY `idx_payment_id_status` (`payment_id`, `status`),
    KEY `idx_tenant_created` (`tenant_id`, `created_at`),
    CONSTRAINT `chk_refund_amount` CHECK (`refund_amount` > 0)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='退款单';

CREATE TABLE `refund_attempt` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `tenant_id` BIGINT NOT NULL COMMENT '租户ID',
    `refund_id` BIGINT NOT NULL COMMENT 'Pay退款单ID',
    `refund_no` VARCHAR(64) NOT NULL COMMENT 'Pay退款单号',
    `attempt_no` INT NOT NULL COMMENT '本退款单内执行序号，从1开始',
    `provider_type` VARCHAR(32) NOT NULL COMMENT '执行提供方类型，如ACCOUNT、WECHAT、ALIPAY',
    `provider_account_ref` VARCHAR(128) DEFAULT NULL COMMENT '提供方账户/配置引用，不透明字符串；不适用时为空',
    `request_no` VARCHAR(64) NOT NULL COMMENT 'Pay生成的退款执行幂等号，重试时保持不变',
    `provider_transaction_no` VARCHAR(128) DEFAULT NULL COMMENT '提供方返回的退款流水号',
    `amount` BIGINT NOT NULL COMMENT '本次执行退款金额',
    `status` TINYINT NOT NULL DEFAULT 0 COMMENT '0待执行 1处理中 2成功 3明确失败 4结果未知',
    `request_at` DATETIME(3) DEFAULT NULL COMMENT '发起执行时间',
    `finished_at` DATETIME(3) DEFAULT NULL COMMENT '执行结束时间',
    `error_code` VARCHAR(64) DEFAULT NULL COMMENT '错误码',
    `error_message` VARCHAR(500) DEFAULT NULL COMMENT '错误信息',
    `request_snapshot` JSON DEFAULT NULL COMMENT '请求摘要，禁止保存密钥等敏感信息',
    `response_snapshot` JSON DEFAULT NULL COMMENT '响应摘要，注意脱敏',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_refund_attempt_no` (`refund_id`, `attempt_no`),
    UNIQUE KEY `uk_tenant_request_no` (`tenant_id`, `request_no`),
    UNIQUE KEY `uk_provider_transaction` (`tenant_id`, `provider_type`, `provider_transaction_no`),
    KEY `idx_refund_status` (`refund_id`, `status`),
    KEY `idx_provider_account_ref` (`tenant_id`, `provider_type`, `provider_account_ref`)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='退款执行尝试';

CREATE TABLE `idempotency_record` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `tenant_id` BIGINT NOT NULL COMMENT '租户ID',
    `operation` VARCHAR(64) NOT NULL COMMENT '操作类型，如CREATE_PAYMENT、CREATE_REFUND',
    `idempotency_key` VARCHAR(128) NOT NULL COMMENT '调用方提供的幂等键',
    `request_hash` CHAR(64) NOT NULL COMMENT '规范化请求体SHA-256',
    `resource_type` VARCHAR(32) DEFAULT NULL COMMENT '资源类型，如PAYMENT、REFUND',
    `resource_no` VARCHAR(64) DEFAULT NULL COMMENT '关联业务单号',
    `status` TINYINT NOT NULL DEFAULT 0 COMMENT '0处理中 1成功 2最终失败',
    `response_json` JSON DEFAULT NULL COMMENT '可重放的响应内容',
    `expire_at` DATETIME(3) DEFAULT NULL COMMENT '可选过期时间；业务唯一约束仍需保留',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_tenant_operation_key` (`tenant_id`, `operation`, `idempotency_key`),
    KEY `idx_resource` (`tenant_id`, `resource_type`, `resource_no`),
    KEY `idx_expire_at` (`expire_at`)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='接口幂等记录';

CREATE TABLE `outbox_message` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `tenant_id` BIGINT NOT NULL COMMENT '租户ID',
    `event_id` VARCHAR(64) NOT NULL COMMENT '全局事件ID',
    `aggregate_type` VARCHAR(32) NOT NULL COMMENT 'PAYMENT或REFUND',
    `aggregate_id` BIGINT NOT NULL COMMENT '聚合根ID',
    `aggregate_no` VARCHAR(64) NOT NULL COMMENT '支付单号或退款单号',
    `event_type` VARCHAR(64) NOT NULL COMMENT '事件类型，如PAYMENT_SUCCESS、REFUND_SUCCESS',
    `payload` JSON NOT NULL COMMENT '事件内容',
    `status` TINYINT NOT NULL DEFAULT 0 COMMENT '0待发送 1发送中 2已发送 3发送失败待重试',
    `retry_count` INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
    `next_retry_at` DATETIME(3) DEFAULT NULL COMMENT '下次重试时间',
    `published_at` DATETIME(3) DEFAULT NULL COMMENT '发送成功时间',
    `last_error` VARCHAR(1000) DEFAULT NULL COMMENT '最近一次错误',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_event_id` (`event_id`),
    KEY `idx_status_retry` (`status`, `next_retry_at`),
    KEY `idx_aggregate` (`tenant_id`, `aggregate_type`, `aggregate_id`),
    KEY `idx_aggregate_event` (`tenant_id`, `aggregate_no`, `event_type`)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='事务消息发件箱';

-- Implementation notes:
-- 1. Example today: payment_method='BALANCE', provider_type='ACCOUNT'.
--    Future methods/providers can be added without Account-specific columns.
-- 2. provider_account_ref is an opaque provider-owned configuration/account reference.
--    It is not an Account Service account_id. Leave NULL if the provider needs no account selector.
-- 3. Pay creates request_no once per attempt and passes it as provider idempotency key.
--    Retry/query the same attempt with the same request_no; a new attempt gets a new request_no.
-- 4. Same API idempotency key + same request_hash returns the original result.
--    Same key + different request_hash must be rejected.
-- 5. Keep business uniqueness on (tenant_id, trade_payment_record_id) and
--    (tenant_id, trade_refund_order_id); API idempotency alone is insufficient.
-- 6. Account Provider calls Account Service. Account Service atomically deduplicates request_no
--    and posts the debit/credit ledger entry. Pay never reads/writes the balance as source of truth.
-- 7. Timeout is UNKNOWN, not failure. Query/retry with the same request_no.
-- 8. Reserve refund amount transactionally before execution:
--    refunding_amount += refund_amount, subject to
--    refunded_amount + refunding_amount + refund_amount <= paid_amount.
--    On confirmed failure/close release reservation; on UNKNOWN keep it reserved.
-- 9. Only confirmed payment success increases paid_amount. Only confirmed refund success
--    moves the amount from refunding_amount to refunded_amount.
-- 10. V1 assumes one Trade refund order maps to one Pay refund and one original Pay payment.
--     If one Trade refund spans multiple payments, add a refund allocation table and revise
--     the unique constraint on (tenant_id, trade_refund_order_id).
-- 11. This design does not include provider routing/configuration tables yet. Add them only
--     when real multi-account routing requirements exist; do not put provider-specific fields
--     into payment/refund core records.
-- 12. One Trade order maps to exactly one payment (uk_tenant_order); a new pay attempt reuses
--     the same payment and inserts a new payment_attempt (attempt_no + 1).
-- 13. Create/close race is closed by a two-phase idempotency gate, never by timing:
--     Create path: INSERT idempotency_record(CREATE_PAYMENT, orderNo) -> phase 2 re-checks
--     idempotency_record(CLOSE_PAYMENT, orderNo); if present the payment is created already
--     CLOSED (status=4), otherwise created UNPAID (status=0).
--     Close path: INSERT idempotency_record(CLOSE_PAYMENT, orderNo) -> phase 2 looks up
--     payment by (tenant_id, order_id) FOR UPDATE; if present close it and return CLOSED,
--     otherwise return REGISTERED (create path will observe the marker).
--     Both path markers are unique keys, so concurrent duplicates are settled by the DB.
-- 14. PAYMENT_CREATED outbox event carries the resulting payment status (0 created unpaid,
--     4 created already closed) so Trade can terminate its placeholder record deterministically.
