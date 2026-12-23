
-- ============================================================
-- E-commerce SaaS - Account Service V1
-- MySQL 8.0.16+
-- Engine: InnoDB
-- Charset: utf8mb4
-- Collation: utf8mb4_0900_ai_ci
--
-- IDs are application-generated.
-- Money uses BIGINT minor units.
-- No cross-service foreign keys.
--
-- Responsibilities:
-- 1. Account management
-- 2. Balance management
-- 3. Balance freeze / capture / release
-- 4. Account credit / debit
-- 5. Immutable account ledger
-- 6. Idempotent financial operations
-- 7. Manual adjustment
-- 8. Transactional outbox
--
-- ============================================================


CREATE DATABASE IF NOT EXISTS account_db CHARACTER
SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

USE account_db;


-- ============================================================
-- 1. account
-- Account master
-- ============================================================

CREATE TABLE account
(
    id BIGINT NOT NULL COMMENT 'Account ID',
    tenant_id BIGINT NOT NULL DEFAULT 0 COMMENT 'Tenant ID',
    shop_id BIGINT NOT NULL DEFAULT 0 COMMENT 'Shop ID',
    account_no VARCHAR(64) NOT NULL COMMENT 'Account number',
    owner_type TINYINT NOT NULL COMMENT '1 User 2 Shop 3 Tenant 4 Platform',
    owner_id BIGINT NOT NULL COMMENT 'Account owner ID',
    account_type TINYINT NOT NULL COMMENT '1 Balance 2 Deposit 3 Settlement',
    currency CHAR(3) NOT NULL COMMENT 'ISO 4217 currency code',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1 Active 2 Frozen 3 Closed',
    available_balance BIGINT NOT NULL DEFAULT 0 COMMENT 'Available balance',
    frozen_balance BIGINT NOT NULL DEFAULT 0 COMMENT 'Frozen balance',
    total_balance BIGINT NOT NULL DEFAULT 0 COMMENT 'Total balance',
    total_income BIGINT NOT NULL DEFAULT 0 COMMENT 'Cumulative income',
    total_expense BIGINT NOT NULL DEFAULT 0 COMMENT 'Cumulative expense',
    version BIGINT NOT NULL DEFAULT 0 COMMENT 'Optimistic lock version',
    opened_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    closed_at DATETIME(3) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_account_no(account_no),
    UNIQUE KEY uk_account_owner(tenant_id, shop_id, owner_type, owner_id, account_type, currency),
    UNIQUE KEY uk_tenant_shop_id(tenant_id, shop_id, id),
    KEY idx_owner(owner_type, owner_id),
    KEY idx_status(tenant_id, shop_id, status, created_at),
    CONSTRAINT chk_account_owner_type CHECK (owner_type IN (1, 2, 3, 4)),
    CONSTRAINT chk_account_type CHECK (account_type IN (1, 2, 3)),
    CONSTRAINT chk_account_status CHECK (status IN (1, 2, 3)),
    CONSTRAINT chk_account_balance CHECK (available_balance >= 0 AND frozen_balance >= 0 AND total_balance >= 0 AND total_balance = available_balance + frozen_balance),
    CONSTRAINT chk_account_total_amount CHECK (total_income >= 0 AND total_expense >= 0),
    CONSTRAINT chk_account_version CHECK (version >= 0)
) ENGINE = InnoDB COMMENT = 'Account master';


-- ============================================================
-- 2. account_transaction
-- Financial transaction
--
-- Transaction types:
-- 1 CREDIT
-- 2 DEBIT
-- 3 FREEZE
-- 4 CAPTURE_FROZEN
-- 5 RELEASE_FROZEN
-- 6 REFUND_CREDIT
-- 7 ADJUSTMENT
--
-- business_event_no:
-- Unique business event identifier within account/type scope.
-- Supports multiple independent refund events.
-- ============================================================

CREATE TABLE account_transaction
(
    id BIGINT NOT NULL COMMENT 'Transaction ID',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    shop_id BIGINT NOT NULL DEFAULT 0,
    account_id BIGINT NOT NULL COMMENT 'Account ID',
    transaction_no VARCHAR(64) NOT NULL COMMENT 'Transaction number',
    transaction_type TINYINT NOT NULL COMMENT '1 Credit 2 Debit 3 Freeze 4 Capture 5 Release 6 Refund 7 Adjustment',
    amount BIGINT NOT NULL COMMENT 'Amount in minor currency units',
    currency CHAR(3) NOT NULL COMMENT 'Currency',
    business_type VARCHAR(64) NOT NULL COMMENT 'PAYMENT / REFUND / RECHARGE / ADJUSTMENT',
    business_no VARCHAR(128) NOT NULL COMMENT 'External business number',
    business_event_no VARCHAR(128) NOT NULL COMMENT 'Unique business event number',
    business_ref_id BIGINT DEFAULT NULL COMMENT 'External business record ID',
    related_transaction_id BIGINT DEFAULT NULL COMMENT 'Related transaction ID',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1 Success 2 Failed',
    remark VARCHAR(512) DEFAULT NULL,
    occurred_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_transaction_no(transaction_no),
    UNIQUE KEY uk_tenant_shop_id(tenant_id, shop_id, id),
    UNIQUE KEY uk_transaction_account(tenant_id, shop_id, account_id, id),
    UNIQUE KEY uk_business_event(tenant_id, shop_id, account_id, business_type, business_event_no, transaction_type),
    KEY idx_account_time(tenant_id, shop_id, account_id, occurred_at),
    KEY idx_business(tenant_id, business_type, business_no),
    KEY idx_related_transaction(tenant_id, shop_id, account_id, related_transaction_id),
    CONSTRAINT fk_account_transaction_account FOREIGN KEY(tenant_id, shop_id, account_id) REFERENCES account(tenant_id, shop_id, id),
    CONSTRAINT fk_account_transaction_related FOREIGN KEY(tenant_id, shop_id, account_id, related_transaction_id) REFERENCES account_transaction(tenant_id, shop_id, account_id, id),
    CONSTRAINT chk_account_transaction_type CHECK (transaction_type IN (1, 2, 3, 4, 5, 6, 7)),
    CONSTRAINT chk_account_transaction_amount CHECK (amount > 0),
    CONSTRAINT chk_account_transaction_status CHECK (status IN (1, 2))
) ENGINE = InnoDB COMMENT = 'Account financial transaction';


-- ============================================================
-- 3. account_operation
-- Idempotency operation record
--
-- Same key + same hash:
-- Return original result.
--
-- Same key + different hash:
-- Reject as idempotency conflict.
--
-- Idempotency scope:
-- tenant + shop + account + operation_type + idempotency_key
-- ============================================================

CREATE TABLE account_operation
    (
    id BIGINT NOT NULL COMMENT 'Operation ID',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    shop_id BIGINT NOT NULL DEFAULT 0,
    account_id BIGINT NOT NULL COMMENT 'Account ID',
    operation_type TINYINT NOT NULL COMMENT '1 Credit 2 Debit 3 Freeze 4 Capture 5 Release 6 Refund 7 Adjustment',
    idempotency_key VARCHAR(128) NOT NULL COMMENT 'Idempotency key',
    request_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT 'SHA256 request hash',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0 Processing 1 Success 2 Failed',
    transaction_id BIGINT DEFAULT NULL COMMENT 'Related transaction ID',
    result_code VARCHAR(64) DEFAULT NULL,
    result_message VARCHAR(512) DEFAULT NULL,
    result_payload JSON DEFAULT NULL COMMENT 'Operation result snapshot',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    completed_at DATETIME(3) DEFAULT NULL,
    PRIMARY KEY(id),
    UNIQUE KEY uk_operation_idempotency(tenant_id, shop_id, account_id, operation_type, idempotency_key),
    KEY idx_account_created(tenant_id, shop_id, account_id, created_at),
    KEY idx_operation_transaction(tenant_id, shop_id, account_id, transaction_id),
    CONSTRAINT fk_account_operation_account FOREIGN KEY(tenant_id, shop_id, account_id) REFERENCES account(tenant_id, shop_id, id),
    CONSTRAINT fk_account_operation_transaction FOREIGN KEY(tenant_id, shop_id, account_id, transaction_id) REFERENCES account_transaction(tenant_id, shop_id, account_id, id),
    CONSTRAINT chk_account_operation_type CHECK (operation_type IN (1, 2, 3, 4, 5, 6, 7)),
    CONSTRAINT chk_account_operation_status CHECK (status IN (0, 1, 2)),
    CONSTRAINT chk_account_operation_completion CHECK ((status = 0 AND completed_at IS NULL) OR (status IN (1, 2) AND completed_at IS NOT NULL))
    ) ENGINE = InnoDB COMMENT = 'Account idempotency operation record';


-- ============================================================
-- 4. account_freeze
-- Balance freeze record
--
-- V1 supports full capture or full release only.
--
-- Status:
-- 1 FROZEN
-- 2 CAPTURED
-- 3 RELEASED
--
-- A freeze cannot be reused after reaching a terminal state.
-- ============================================================

CREATE TABLE account_freeze
(
    id BIGINT NOT NULL COMMENT 'Freeze ID',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    shop_id BIGINT NOT NULL DEFAULT 0,
    account_id BIGINT NOT NULL COMMENT 'Account ID',
    freeze_no VARCHAR(64) NOT NULL COMMENT 'Freeze number',
    business_type VARCHAR(64) NOT NULL,
    business_no VARCHAR(128) NOT NULL,
    amount BIGINT NOT NULL COMMENT 'Frozen amount',
    currency CHAR(3) NOT NULL,
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1 Frozen 2 Captured 3 Released',
    freeze_transaction_id BIGINT NOT NULL,
    capture_transaction_id BIGINT DEFAULT NULL,
    release_transaction_id BIGINT DEFAULT NULL,
    expired_at DATETIME(3) DEFAULT NULL,
    captured_at DATETIME(3) DEFAULT NULL,
    released_at DATETIME(3) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_freeze_no(freeze_no),
    UNIQUE KEY uk_business_freeze(tenant_id, shop_id, account_id, business_type, business_no),
    UNIQUE KEY uk_tenant_shop_id(tenant_id, shop_id, id),
    UNIQUE KEY uk_freeze_transaction(tenant_id, freeze_transaction_id),
    UNIQUE KEY uk_capture_transaction(tenant_id, capture_transaction_id),
    UNIQUE KEY uk_release_transaction(tenant_id, release_transaction_id),
    KEY idx_account_status(tenant_id, shop_id, account_id, status),
    KEY idx_expired(status, expired_at),
    CONSTRAINT fk_account_freeze_account FOREIGN KEY(tenant_id, shop_id, account_id) REFERENCES account(tenant_id, shop_id, id),
    CONSTRAINT fk_account_freeze_transaction FOREIGN KEY(tenant_id, shop_id, account_id, freeze_transaction_id) REFERENCES account_transaction(tenant_id, shop_id, account_id, id),
    CONSTRAINT fk_account_capture_transaction FOREIGN KEY(tenant_id, shop_id, account_id, capture_transaction_id) REFERENCES account_transaction(tenant_id, shop_id, account_id, id),
    CONSTRAINT fk_account_release_transaction FOREIGN KEY(tenant_id, shop_id, account_id, release_transaction_id) REFERENCES account_transaction(tenant_id, shop_id, account_id, id),
    CONSTRAINT chk_account_freeze_amount CHECK (amount > 0),
    CONSTRAINT chk_account_freeze_status CHECK (status IN (1, 2, 3)),
    CONSTRAINT chk_account_freeze_terminal_time CHECK ((status = 1 AND captured_at IS NULL AND released_at IS NULL AND capture_transaction_id IS NULL AND release_transaction_id IS NULL) OR (status = 2 AND captured_at IS NOT NULL AND released_at IS NULL AND capture_transaction_id IS NOT NULL AND release_transaction_id IS NULL) OR (status = 3 AND captured_at IS NULL AND released_at IS NOT NULL AND capture_transaction_id IS NULL AND release_transaction_id IS NOT NULL))
) ENGINE = InnoDB COMMENT = 'Account balance freeze record';


-- ============================================================
-- 5. account_ledger
-- Immutable account ledger
--
-- available_delta:
--   Positive = increase available balance
--   Negative = decrease available balance
--
-- frozen_delta:
--   Positive = increase frozen balance
--   Negative = decrease frozen balance
--
-- total_delta = available_delta + frozen_delta
--
-- One row represents one transaction balance change.
-- ============================================================

CREATE TABLE account_ledger
(
    id BIGINT NOT NULL COMMENT 'Ledger ID',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    shop_id BIGINT NOT NULL DEFAULT 0,
    account_id BIGINT NOT NULL COMMENT 'Account ID',
    transaction_id BIGINT NOT NULL COMMENT 'Transaction ID',
    transaction_no VARCHAR(64) NOT NULL,
    sequence_no SMALLINT NOT NULL DEFAULT 1 COMMENT 'Transaction ledger sequence',
    transaction_type TINYINT NOT NULL,
    available_delta BIGINT NOT NULL DEFAULT 0,
    frozen_delta BIGINT NOT NULL DEFAULT 0,
    total_delta BIGINT NOT NULL DEFAULT 0,
    available_balance BIGINT NOT NULL,
    frozen_balance BIGINT NOT NULL,
    total_balance BIGINT NOT NULL,
    currency CHAR(3) NOT NULL,
    business_type VARCHAR(64) NOT NULL,
    business_no VARCHAR(128) NOT NULL,
    remark VARCHAR(512) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_transaction_sequence(tenant_id, transaction_id, sequence_no),
    KEY idx_account_time(tenant_id, shop_id, account_id, created_at),
    KEY idx_transaction_no(tenant_id, transaction_no),
    KEY idx_business(tenant_id, business_type, business_no),
    CONSTRAINT fk_account_ledger_account FOREIGN KEY(tenant_id, shop_id, account_id) REFERENCES account(tenant_id, shop_id, id),
    CONSTRAINT fk_account_ledger_transaction FOREIGN KEY(tenant_id, shop_id, account_id, transaction_id) REFERENCES account_transaction(tenant_id, shop_id, account_id, id),
    CONSTRAINT chk_account_ledger_type CHECK (transaction_type IN (1, 2, 3, 4, 5, 6, 7)),
    CONSTRAINT chk_account_ledger_sequence CHECK (sequence_no > 0),
    CONSTRAINT chk_account_ledger_delta CHECK (total_delta = available_delta + frozen_delta),
    CONSTRAINT chk_account_ledger_balance CHECK (available_balance >= 0 AND frozen_balance >= 0 AND total_balance >= 0 AND total_balance = available_balance + frozen_balance)
) ENGINE = InnoDB COMMENT = 'Immutable account financial ledger';


-- ============================================================
-- 6. account_adjustment
-- Manual financial adjustment
--
-- Status:
-- 0 Pending approval
-- 1 Approved
-- 2 Rejected
-- 3 Executed
-- 4 Cancelled
--
-- Applicant and approver must be different.
-- ============================================================

CREATE TABLE account_adjustment
(
    id BIGINT NOT NULL COMMENT 'Adjustment ID',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    shop_id BIGINT NOT NULL DEFAULT 0,
    account_id BIGINT NOT NULL COMMENT 'Account ID',
    adjustment_no VARCHAR(64) NOT NULL,
    adjustment_type TINYINT NOT NULL COMMENT '1 Increase balance 2 Decrease balance',
    amount BIGINT NOT NULL,
    reason_code VARCHAR(64) NOT NULL,
    reason_desc VARCHAR(512) NOT NULL,
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0 Pending 1 Approved 2 Rejected 3 Executed 4 Cancelled',
    applicant_id BIGINT NOT NULL,
    approver_id BIGINT DEFAULT NULL,
    approval_remark VARCHAR(512) DEFAULT NULL,
    transaction_id BIGINT DEFAULT NULL,
    applied_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    approved_at DATETIME(3) DEFAULT NULL,
    executed_at DATETIME(3) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_adjustment_no(tenant_id, adjustment_no),
    UNIQUE KEY uk_adjustment_transaction(tenant_id, shop_id, account_id, transaction_id),
    KEY idx_account_status(tenant_id, shop_id, account_id, status, created_at),
    CONSTRAINT fk_account_adjustment_account FOREIGN KEY(tenant_id, shop_id, account_id) REFERENCES account(tenant_id, shop_id, id),
    CONSTRAINT fk_account_adjustment_transaction FOREIGN KEY(tenant_id, shop_id, account_id, transaction_id) REFERENCES account_transaction(tenant_id, shop_id, account_id, id),
    CONSTRAINT chk_account_adjustment_type CHECK (adjustment_type IN (1, 2)),
    CONSTRAINT chk_account_adjustment_amount CHECK (amount > 0),
    CONSTRAINT chk_account_adjustment_status CHECK (status IN (0, 1, 2, 3, 4)),
    CONSTRAINT chk_account_adjustment_approver CHECK (approver_id IS NULL OR applicant_id <> approver_id),
    CONSTRAINT chk_account_adjustment_approval_time CHECK ((status = 0 AND approver_id IS NULL AND approved_at IS NULL AND executed_at IS NULL AND transaction_id IS NULL) OR (status IN (1, 2) AND approver_id IS NOT NULL AND approved_at IS NOT NULL AND executed_at IS NULL AND transaction_id IS NULL) OR (status = 3 AND approver_id IS NOT NULL AND approved_at IS NOT NULL AND executed_at IS NOT NULL AND transaction_id IS NOT NULL) OR (status = 4 AND executed_at IS NULL AND transaction_id IS NULL))
) ENGINE = InnoDB COMMENT = 'Manual account adjustment';


-- ============================================================
-- 7. outbox_message
-- Transactional outbox
--
-- Business transaction and outbox event must commit
-- in the same local database transaction.
--
-- aggregate_version:
-- Account version after the balance mutation.
-- Used by downstream consumers for ordering detection.
-- ============================================================

CREATE TABLE outbox_message
(
    id BIGINT NOT NULL COMMENT 'Message ID',
    tenant_id BIGINT NOT NULL DEFAULT 0,
    shop_id BIGINT NOT NULL DEFAULT 0,
    event_id VARCHAR(64) NOT NULL COMMENT 'Global event ID',
    aggregate_type VARCHAR(64) NOT NULL COMMENT 'ACCOUNT',
    aggregate_id BIGINT NOT NULL COMMENT 'Account ID',
    aggregate_version BIGINT NOT NULL COMMENT 'Account version after mutation',
    event_type VARCHAR(128) NOT NULL,
    payload JSON NOT NULL,
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0 Pending 1 Published 2 Failed',
    retry_count INT NOT NULL DEFAULT 0,
    next_retry_at DATETIME(3) DEFAULT NULL,
    last_error VARCHAR(1024) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    published_at DATETIME(3) DEFAULT NULL,
    PRIMARY KEY(id),
    UNIQUE KEY uk_event_id(event_id),
    KEY idx_publish(status, next_retry_at, created_at),
    KEY idx_aggregate(tenant_id, shop_id, aggregate_type, aggregate_id, aggregate_version),
    CONSTRAINT chk_account_outbox_status CHECK (status IN (0, 1, 2)),
    CONSTRAINT chk_account_outbox_retry CHECK (retry_count >= 0),
    CONSTRAINT chk_account_outbox_version CHECK (aggregate_version >= 0),
    CONSTRAINT chk_account_outbox_publish_time CHECK ((status = 1 AND published_at IS NOT NULL) OR (status IN (0, 2) AND published_at IS NULL))
) ENGINE = InnoDB COMMENT = 'Account transactional outbox';


-- ============================================================
-- END OF ACCOUNT SERVICE V1 DDL
-- ============================================================
