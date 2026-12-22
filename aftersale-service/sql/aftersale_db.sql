-- ============================================================
-- E-commerce SaaS - Aftersale Service V1
-- MySQL 8.0.16+ / InnoDB / utf8mb4
--
-- Scope:
--   * Aftersale application, audit, return shipment and inspection
--   * Refund orchestration references Trade refund orders/items
--   * Return-to-stock operations reference Inventory operation numbers
--
-- Rules:
--   * IDs are application-generated (e.g. Snowflake).
--   * Money uses BIGINT minor units.
--   * No cross-service foreign keys.
--   * shop_id is the business shop, NOT Inventory stock owner shop_id.
--   * Cross-service IDs/numbers are references and must be validated by APIs/events.
--   * All aggregate counters and cross-row quantity limits are maintained
--     transactionally by the application under row locks.
-- ============================================================

CREATE DATABASE IF NOT EXISTS aftersale_db CHARACTER
SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

USE aftersale_db;

-- ------------------------------------------------------------
-- 1. aftersale_order
-- ------------------------------------------------------------
CREATE TABLE aftersale_order
(
    id BIGINT NOT NULL COMMENT '售后单ID',
    tenant_id BIGINT NOT NULL COMMENT '租户ID',
    shop_id BIGINT NOT NULL COMMENT '业务所属店铺ID',
    aftersale_no VARCHAR(64) NOT NULL COMMENT '售后单号',
    order_id BIGINT NOT NULL COMMENT 'Trade订单ID',
    order_no VARCHAR(64) NOT NULL COMMENT 'Trade订单号快照',
    user_id BIGINT NOT NULL COMMENT '消费者用户ID',
    currency CHAR(3) NOT NULL DEFAULT 'CNY' COMMENT '币种',
    type TINYINT NOT NULL COMMENT '售后类型：1仅退款 2退货退款',
    status TINYINT NOT NULL DEFAULT 10 COMMENT '10申请中 20审核通过 30审核拒绝 40等待退货 50退货运输中 60待验收/已签收 70验收不通过 80处理中 90退款中 110完成 120取消',
    reason_code VARCHAR(32) NOT NULL COMMENT '售后原因编码',
    reason_desc VARCHAR(512) DEFAULT NULL COMMENT '售后原因描述',
    reject_reason VARCHAR(512) DEFAULT NULL COMMENT '审核拒绝原因',
    apply_amount BIGINT NOT NULL DEFAULT 0 COMMENT '申请退款金额',
    approved_amount BIGINT NOT NULL DEFAULT 0 COMMENT '审核通过退款金额',
    refunding_amount BIGINT NOT NULL DEFAULT 0 COMMENT '退款处理中金额',
    refunded_amount BIGINT NOT NULL DEFAULT 0 COMMENT '已退款金额',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    applied_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    approved_at DATETIME(3) DEFAULT NULL,
    completed_at DATETIME(3) DEFAULT NULL,
    cancelled_at DATETIME(3) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_tenant_aftersale_no(tenant_id, aftersale_no),
    UNIQUE KEY uk_tenant_shop_aftersale_id(tenant_id, shop_id, id),
    KEY idx_order(tenant_id, shop_id, order_id, created_at),
    KEY idx_order_no(tenant_id, order_no),
    KEY idx_user_created(tenant_id, user_id, created_at),
    KEY idx_shop_status_created(tenant_id, shop_id, status, created_at),
    CONSTRAINT chk_aftersale_type CHECK (type IN (1, 2)),
    CONSTRAINT chk_aftersale_status CHECK (status IN (10, 20, 30, 40, 50, 60, 70, 80, 90, 110, 120)),
    CONSTRAINT chk_aftersale_amount CHECK (apply_amount >= 0 AND approved_amount >= 0 AND refunding_amount >= 0 AND refunded_amount >= 0 AND refunded_amount + refunding_amount <= approved_amount)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '售后主单';


-- ------------------------------------------------------------
-- 2. aftersale_item
-- ------------------------------------------------------------
CREATE TABLE aftersale_item
(
    id BIGINT NOT NULL COMMENT '售后商品明细ID',
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    aftersale_id BIGINT NOT NULL COMMENT '售后单ID',
    order_item_id BIGINT NOT NULL COMMENT 'Trade原订单商品明细ID',
    sku_id BIGINT NOT NULL COMMENT '原SKU ID',
    product_name VARCHAR(255) NOT NULL COMMENT '商品名称快照',
    sku_name VARCHAR(255) NOT NULL COMMENT 'SKU名称快照',
    sku_image VARCHAR(512) DEFAULT NULL COMMENT 'SKU图片快照',
    unit_price BIGINT NOT NULL DEFAULT 0 COMMENT '原订单成交单价快照',
    original_amount BIGINT NOT NULL DEFAULT 0 COMMENT '原商品金额快照',
    discount_amount BIGINT NOT NULL DEFAULT 0 COMMENT '优惠分摊金额快照',
    payable_amount BIGINT NOT NULL DEFAULT 0 COMMENT '商品实付金额快照',
    apply_qty BIGINT NOT NULL COMMENT '申请售后数量',
    approved_qty BIGINT NOT NULL DEFAULT 0 COMMENT '审核通过数量',
    refunding_qty BIGINT NOT NULL DEFAULT 0 COMMENT '退款处理中数量',
    refunded_qty BIGINT NOT NULL DEFAULT 0 COMMENT '已退款对应数量',
    apply_amount BIGINT NOT NULL DEFAULT 0 COMMENT '申请退款金额',
    approved_amount BIGINT NOT NULL DEFAULT 0 COMMENT '审核通过金额',
    refunding_amount BIGINT NOT NULL DEFAULT 0 COMMENT '退款处理中金额',
    refunded_amount BIGINT NOT NULL DEFAULT 0 COMMENT '已退款金额',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_tenant_shop_aftersale_item(tenant_id, shop_id, aftersale_id, id),
    KEY idx_aftersale(tenant_id, shop_id, aftersale_id),
    KEY idx_order_item(tenant_id, shop_id, order_item_id),
    KEY idx_sku(tenant_id, shop_id, sku_id),
    CONSTRAINT fk_aftersale_item_order FOREIGN KEY(tenant_id, shop_id, aftersale_id) REFERENCES aftersale_order(tenant_id, shop_id, id),
    CONSTRAINT chk_aftersale_item_qty CHECK (apply_qty > 0 AND approved_qty >= 0 AND approved_qty <= apply_qty AND refunding_qty >= 0 AND refunded_qty >= 0 AND refunding_qty + refunded_qty <= approved_qty),
    CONSTRAINT chk_aftersale_item_amount CHECK (unit_price >= 0 AND original_amount >= 0 AND discount_amount >= 0 AND payable_amount >= 0 AND apply_amount >= 0 AND approved_amount >= 0 AND refunding_amount >= 0 AND refunded_amount >= 0 AND approved_amount <= apply_amount AND refunding_amount + refunded_amount <= approved_amount)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '售后商品明细';


-- ------------------------------------------------------------
-- 3. aftersale_evidence
-- ------------------------------------------------------------
CREATE TABLE aftersale_evidence
(
    id BIGINT NOT NULL COMMENT '凭证ID',
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    aftersale_id BIGINT NOT NULL,
    aftersale_item_id BIGINT DEFAULT NULL COMMENT '可选：关联售后商品明细',
    media_type TINYINT NOT NULL COMMENT '1图片 2视频',
    file_url VARCHAR(1024) NOT NULL COMMENT '文件URL或对象存储Key',
    file_name VARCHAR(255) DEFAULT NULL,
    file_size BIGINT DEFAULT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    KEY idx_aftersale(tenant_id, shop_id, aftersale_id, created_at),
    KEY idx_aftersale_item(tenant_id, shop_id, aftersale_id, aftersale_item_id),
    CONSTRAINT fk_evidence_order FOREIGN KEY(tenant_id, shop_id, aftersale_id) REFERENCES aftersale_order(tenant_id, shop_id, id),
    CONSTRAINT fk_evidence_item FOREIGN KEY(tenant_id, shop_id, aftersale_id, aftersale_item_id) REFERENCES aftersale_item(tenant_id, shop_id, aftersale_id, id),
    CONSTRAINT chk_evidence_type CHECK (media_type IN (1, 2)),
    CONSTRAINT chk_evidence_size CHECK (file_size IS NULL OR file_size >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '售后凭证';


-- ------------------------------------------------------------
-- 4. aftersale_audit_record
-- Multiple audit/re-audit records are preserved.
-- ------------------------------------------------------------
CREATE TABLE aftersale_audit_record
(
    id BIGINT NOT NULL COMMENT '审核记录ID',
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    aftersale_id BIGINT NOT NULL,
    audit_round INT NOT NULL DEFAULT 1 COMMENT '审核轮次',
    audit_result TINYINT NOT NULL COMMENT '1通过 2拒绝 3要求补充材料',
    approved_amount BIGINT NOT NULL DEFAULT 0 COMMENT '本次审核通过金额',
    auditor_type TINYINT NOT NULL COMMENT '1商家员工 2平台管理员 3系统',
    auditor_id BIGINT DEFAULT NULL,
    audit_remark VARCHAR(512) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_aftersale_audit_round(tenant_id, shop_id, aftersale_id, audit_round),
    KEY idx_auditor_time(tenant_id, auditor_type, auditor_id, created_at),
    CONSTRAINT fk_audit_order FOREIGN KEY(tenant_id, shop_id, aftersale_id) REFERENCES aftersale_order(tenant_id, shop_id, id),
    CONSTRAINT chk_audit_result CHECK (audit_result IN (1, 2, 3)),
    CONSTRAINT chk_audit_amount CHECK (approved_amount >= 0),
    CONSTRAINT chk_auditor_type CHECK (auditor_type IN (1, 2, 3))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '售后审核记录';


-- ------------------------------------------------------------
-- 5. aftersale_return_shipment
-- One aftersale may have multiple return parcels.
-- ------------------------------------------------------------
CREATE TABLE aftersale_return_shipment
(
    id BIGINT NOT NULL COMMENT '退货包裹ID',
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    aftersale_id BIGINT NOT NULL,
    return_no VARCHAR(64) NOT NULL COMMENT '退货包裹业务单号',
    carrier_code VARCHAR(64) DEFAULT NULL,
    carrier_name VARCHAR(128) DEFAULT NULL,
    tracking_no VARCHAR(128) DEFAULT NULL,
    sender_name VARCHAR(64) DEFAULT NULL,
    sender_phone VARCHAR(32) DEFAULT NULL,
    receiver_name VARCHAR(64) DEFAULT NULL,
    receiver_phone VARCHAR(32) DEFAULT NULL,
    receiver_address VARCHAR(512) DEFAULT NULL COMMENT '退货地址快照',
    status TINYINT NOT NULL DEFAULT 10 COMMENT '10待寄出 20运输中 30已签收 40物流异常 50已取消',
    shipped_at DATETIME(3) DEFAULT NULL,
    received_at DATETIME(3) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_tenant_return_no(tenant_id, return_no),
    UNIQUE KEY uk_tenant_shop_aftersale_shipment(tenant_id, shop_id, aftersale_id, id),
    UNIQUE KEY uk_tenant_shop_return_shipment(tenant_id, shop_id, id),
    KEY idx_aftersale(tenant_id, shop_id, aftersale_id, created_at),
    KEY idx_tracking_no(tenant_id, carrier_code, tracking_no),
    KEY idx_status_updated(tenant_id, shop_id, status, updated_at),
    CONSTRAINT fk_return_shipment_order FOREIGN KEY(tenant_id, shop_id, aftersale_id) REFERENCES aftersale_order(tenant_id, shop_id, id),
    CONSTRAINT chk_return_shipment_status CHECK (status IN (10, 20, 30, 40, 50)),
    CONSTRAINT chk_return_tracking CHECK ((carrier_code IS NULL AND tracking_no IS NULL) OR (carrier_code IS NOT NULL AND tracking_no IS NOT NULL))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '售后退货包裹';


-- ------------------------------------------------------------
-- 6. aftersale_return_shipment_item
-- ------------------------------------------------------------
CREATE TABLE aftersale_return_shipment_item
(
    id BIGINT NOT NULL COMMENT '退货包裹商品明细ID',
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    aftersale_id BIGINT NOT NULL,
    return_shipment_id BIGINT NOT NULL,
    aftersale_item_id BIGINT NOT NULL,
    return_qty BIGINT NOT NULL COMMENT '本包裹寄回数量',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_shipment_aftersale_item(tenant_id, return_shipment_id, aftersale_item_id),
    KEY idx_aftersale_item(tenant_id, shop_id, aftersale_id, aftersale_item_id),
    CONSTRAINT fk_return_shipment_item_shipment FOREIGN KEY(tenant_id, shop_id, aftersale_id, return_shipment_id) REFERENCES aftersale_return_shipment(tenant_id, shop_id, aftersale_id, id),
    CONSTRAINT fk_return_shipment_item_aftersale_item FOREIGN KEY(tenant_id, shop_id, aftersale_id, aftersale_item_id) REFERENCES aftersale_item(tenant_id, shop_id, aftersale_id, id),
    CONSTRAINT chk_return_shipment_item_qty CHECK (return_qty > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '退货包裹商品明细';


-- ------------------------------------------------------------
-- 7. return_logistics_track
-- ------------------------------------------------------------
CREATE TABLE return_logistics_track
(
    id BIGINT NOT NULL COMMENT '物流轨迹ID',
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    return_shipment_id BIGINT NOT NULL,
    provider_event_id VARCHAR(128) DEFAULT NULL COMMENT '物流商原始事件ID',
    event_fingerprint CHAR(64) DEFAULT NULL COMMENT '本系统生成的事件SHA-256指纹',
    track_status VARCHAR(64) DEFAULT NULL,
    description VARCHAR(512) NOT NULL,
    location VARCHAR(255) DEFAULT NULL,
    occurred_at DATETIME(3) DEFAULT NULL,
    received_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    raw_payload JSON DEFAULT NULL,
    PRIMARY KEY(id),
    KEY idx_shipment_time(tenant_id, shop_id, return_shipment_id, occurred_at),
    UNIQUE KEY uk_provider_event(tenant_id, return_shipment_id, provider_event_id),
    UNIQUE KEY uk_event_fingerprint(tenant_id, return_shipment_id, event_fingerprint),
    CONSTRAINT fk_return_track_shipment FOREIGN KEY(tenant_id, shop_id, return_shipment_id) REFERENCES aftersale_return_shipment(tenant_id, shop_id, id),
    CONSTRAINT chk_return_track_dedupe CHECK (provider_event_id IS NOT NULL OR event_fingerprint IS NOT NULL)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '退货物流轨迹';


-- ------------------------------------------------------------
-- 8. aftersale_inspection
-- One inspection record per return parcel; re-inspection uses a new round.
-- ------------------------------------------------------------
CREATE TABLE aftersale_inspection
(
    id BIGINT NOT NULL COMMENT '验收记录ID',
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    aftersale_id BIGINT NOT NULL,
    return_shipment_id BIGINT NOT NULL,
    inspection_round INT NOT NULL DEFAULT 1,
    status TINYINT NOT NULL DEFAULT 10 COMMENT '10验收中 20全部通过 30部分通过 40全部不通过',
    inspector_id BIGINT DEFAULT NULL COMMENT '验收人员ID',
    inspector_type TINYINT NOT NULL DEFAULT 1 COMMENT '1商家员工 2平台人员 3系统',
    remark VARCHAR(512) DEFAULT NULL,
    inspected_at DATETIME(3) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_inspection_round(tenant_id, shop_id, return_shipment_id, inspection_round),
    UNIQUE KEY uk_inspection_scope(tenant_id, shop_id, aftersale_id, return_shipment_id, id),
    UNIQUE KEY uk_tenant_shop_aftersale_inspection(tenant_id, shop_id, aftersale_id, id),
    KEY idx_aftersale(tenant_id, shop_id, aftersale_id, created_at),
    CONSTRAINT fk_inspection_return_shipment FOREIGN KEY(tenant_id, shop_id, aftersale_id, return_shipment_id) REFERENCES aftersale_return_shipment(tenant_id, shop_id, aftersale_id, id),
    CONSTRAINT chk_inspection_status CHECK (status IN (10, 20, 30, 40)),
    CONSTRAINT chk_inspector_type CHECK (inspector_type IN (1, 2, 3))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '退货验收记录';


-- ------------------------------------------------------------
-- 9. aftersale_inspection_item
-- ------------------------------------------------------------
CREATE TABLE aftersale_inspection_item
(
    id BIGINT NOT NULL COMMENT '验收商品明细ID',
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    aftersale_id BIGINT NOT NULL,
    inspection_id BIGINT NOT NULL,
    aftersale_item_id BIGINT NOT NULL,
    received_qty BIGINT NOT NULL DEFAULT 0 COMMENT '实际收到数量',
    accepted_qty BIGINT NOT NULL DEFAULT 0 COMMENT '验收通过数量',
    rejected_qty BIGINT NOT NULL DEFAULT 0 COMMENT '验收不通过数量',
    reject_reason_code VARCHAR(32) DEFAULT NULL,
    reject_reason VARCHAR(512) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_inspection_item(tenant_id, inspection_id, aftersale_item_id),
    KEY idx_aftersale_item(tenant_id, shop_id, aftersale_id, aftersale_item_id),
    CONSTRAINT fk_inspection_item_inspection FOREIGN KEY(tenant_id, shop_id, aftersale_id, inspection_id) REFERENCES aftersale_inspection(tenant_id, shop_id, aftersale_id, id),
    CONSTRAINT fk_inspection_item_aftersale_item FOREIGN KEY(tenant_id, shop_id, aftersale_id, aftersale_item_id) REFERENCES aftersale_item(tenant_id, shop_id, aftersale_id, id),
    CONSTRAINT chk_inspection_item_qty CHECK (received_qty >= 0 AND accepted_qty >= 0 AND rejected_qty >= 0 AND accepted_qty + rejected_qty = received_qty)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '退货验收商品明细';


-- ------------------------------------------------------------
-- 10. aftersale_refund_record
-- References Trade refund_order; Aftersale does not execute Pay refunds.
-- Trade refund status: 0 applied 1 approved 2 processing 3 success 4 failed 5 closed.
-- ------------------------------------------------------------
CREATE TABLE aftersale_refund_record
(
    id BIGINT NOT NULL COMMENT '售后退款关联ID',
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    aftersale_id BIGINT NOT NULL,
    trade_refund_order_id BIGINT NOT NULL COMMENT 'Trade退款单ID，跨服务引用',
    refund_no VARCHAR(64) NOT NULL COMMENT 'Trade退款单号',
    refund_amount BIGINT NOT NULL COMMENT '本次退款金额',
    currency CHAR(3) NOT NULL DEFAULT 'CNY',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '与Trade退款单状态一致：0申请中 1审核通过 2退款处理中 3成功 4失败 5关闭',
    failure_reason VARCHAR(512) DEFAULT NULL,
    completed_at DATETIME(3) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_trade_refund_order(tenant_id, trade_refund_order_id),
    UNIQUE KEY uk_refund_no(tenant_id, refund_no),
    UNIQUE KEY uk_tenant_shop_refund_id(tenant_id, shop_id, id),
    UNIQUE KEY uk_tenant_shop_aftersale_refund_id(tenant_id, shop_id, aftersale_id, id),
    KEY idx_aftersale(tenant_id, shop_id, aftersale_id, created_at),
    KEY idx_status_updated(tenant_id, shop_id, status, updated_at),
    CONSTRAINT fk_aftersale_refund_order FOREIGN KEY(tenant_id, shop_id, aftersale_id) REFERENCES aftersale_order(tenant_id, shop_id, id),
    CONSTRAINT chk_aftersale_refund_amount CHECK (refund_amount > 0),
    CONSTRAINT chk_aftersale_refund_status CHECK (status IN (0, 1, 2, 3, 4, 5))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '售后与Trade退款单关联';


-- ------------------------------------------------------------
-- 11. aftersale_refund_item
-- Maps Aftersale items to Trade refund_order_item rows.
-- ------------------------------------------------------------
CREATE TABLE aftersale_refund_item
(
    id BIGINT NOT NULL COMMENT '售后退款商品关联ID',
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    aftersale_id BIGINT NOT NULL,
    aftersale_refund_record_id BIGINT NOT NULL,
    aftersale_item_id BIGINT NOT NULL,
    trade_refund_order_item_id BIGINT NOT NULL COMMENT 'Trade退款商品明细ID，跨服务引用',
    refund_qty BIGINT NOT NULL,
    refund_amount BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_refund_record_aftersale_item(tenant_id, aftersale_refund_record_id, aftersale_item_id),
    UNIQUE KEY uk_trade_refund_item(tenant_id, trade_refund_order_item_id),
    KEY idx_aftersale_item(tenant_id, shop_id, aftersale_id, aftersale_item_id),
    CONSTRAINT fk_refund_item_record FOREIGN KEY(tenant_id, shop_id, aftersale_id, aftersale_refund_record_id) REFERENCES aftersale_refund_record(tenant_id, shop_id, aftersale_id, id),
    CONSTRAINT fk_refund_item_aftersale_item FOREIGN KEY(tenant_id, shop_id, aftersale_id, aftersale_item_id) REFERENCES aftersale_item(tenant_id, shop_id, aftersale_id, id),
    CONSTRAINT chk_refund_item_qty CHECK (refund_qty > 0),
    CONSTRAINT chk_refund_item_amount CHECK (refund_amount > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '售后退款商品关联明细';


-- ------------------------------------------------------------
-- 12. aftersale_inventory_record
-- Inventory operation_no is an external reference to Inventory.stock_operation.
-- shop_id is the business shop; stock_owner_shop_id follows Inventory ownership.
-- ------------------------------------------------------------
CREATE TABLE aftersale_inventory_record
(
    id BIGINT NOT NULL COMMENT '售后库存操作关联ID',
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL COMMENT '业务所属店铺',
    aftersale_id BIGINT NOT NULL,
    aftersale_item_id BIGINT NOT NULL,
    inventory_operation_no VARCHAR(64) NOT NULL COMMENT 'Inventory库存操作业务单号',
    operation_type TINYINT NOT NULL COMMENT '1退货入库 2其他库存调整',
    sku_id BIGINT NOT NULL,
    warehouse_id BIGINT NOT NULL COMMENT 'Inventory仓库ID，跨服务引用',
    stock_owner_shop_id BIGINT NOT NULL DEFAULT 0 COMMENT '库存归属店铺：0租户共享库存，正数为店铺库存',
    quantity BIGINT NOT NULL,
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0待处理 1处理中 2成功 3失败',
    failure_reason VARCHAR(512) DEFAULT NULL,
    completed_at DATETIME(3) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_inventory_operation_no(tenant_id, inventory_operation_no),
    KEY idx_aftersale(tenant_id, shop_id, aftersale_id, created_at),
    KEY idx_aftersale_item(tenant_id, shop_id, aftersale_item_id),
    KEY idx_status_updated(tenant_id, shop_id, status, updated_at),
    CONSTRAINT fk_inventory_record_order FOREIGN KEY(tenant_id, shop_id, aftersale_id) REFERENCES aftersale_order(tenant_id, shop_id, id),
    CONSTRAINT fk_inventory_record_item FOREIGN KEY(tenant_id, shop_id, aftersale_id, aftersale_item_id) REFERENCES aftersale_item(tenant_id, shop_id, aftersale_id, id),
    CONSTRAINT chk_inventory_operation_type CHECK (operation_type IN (1, 2)),
    CONSTRAINT chk_inventory_record_status CHECK (status IN (0, 1, 2, 3)),
    CONSTRAINT chk_inventory_record_qty CHECK (quantity > 0),
    CONSTRAINT chk_stock_owner_shop CHECK (stock_owner_shop_id >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '售后库存操作关联记录';


-- ------------------------------------------------------------
-- 13. aftersale_operation
-- Idempotency record for commands. aftersale_id may be NULL for apply command.
-- ------------------------------------------------------------
CREATE TABLE aftersale_operation
(
    id BIGINT NOT NULL COMMENT '操作记录ID',
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    aftersale_id BIGINT DEFAULT NULL COMMENT '申请创建前可为空',
    operation_type VARCHAR(64) NOT NULL COMMENT '操作类型',
    idempotency_key VARCHAR(128) NOT NULL COMMENT '幂等键',
    request_hash CHAR(64) NOT NULL COMMENT '请求内容SHA-256摘要',
    operator_type TINYINT NOT NULL COMMENT '1消费者 2商家员工 3平台管理员 4系统',
    operator_id BIGINT DEFAULT NULL,
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0处理中 1成功 2明确失败',
    result_code VARCHAR(64) DEFAULT NULL,
    result_message VARCHAR(512) DEFAULT NULL,
    result_payload JSON DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    completed_at DATETIME(3) DEFAULT NULL,
    claim_until DATETIME(3) DEFAULT NULL COMMENT 'RETRY认领租约截止时间（NULL或已过期=可接管；防并发双RETRY）',
    PRIMARY KEY(id),
    UNIQUE KEY uk_operation_idempotency(tenant_id, operation_type, idempotency_key),
    KEY idx_aftersale(tenant_id, shop_id, aftersale_id, created_at),
    CONSTRAINT fk_operation_order FOREIGN KEY(tenant_id, shop_id, aftersale_id) REFERENCES aftersale_order(tenant_id, shop_id, id),
    CONSTRAINT chk_operation_operator CHECK (operator_type IN (1, 2, 3, 4)),
    CONSTRAINT chk_operation_status CHECK (status IN (0, 1, 2))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '售后操作幂等记录';


-- ------------------------------------------------------------
-- 14. aftersale_log
-- ------------------------------------------------------------
CREATE TABLE aftersale_log
(
    id BIGINT NOT NULL COMMENT '日志ID',
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    aftersale_id BIGINT NOT NULL,
    from_status TINYINT DEFAULT NULL,
    to_status TINYINT NOT NULL,
    operation_type VARCHAR(64) NOT NULL,
    operator_type TINYINT NOT NULL COMMENT '1消费者 2商家员工 3平台管理员 4系统',
    operator_id BIGINT DEFAULT NULL,
    remark VARCHAR(512) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    KEY idx_aftersale_time(tenant_id, shop_id, aftersale_id, created_at),
    KEY idx_operator_time(tenant_id, operator_type, operator_id, created_at),
    CONSTRAINT fk_aftersale_log_order FOREIGN KEY(tenant_id, shop_id, aftersale_id) REFERENCES aftersale_order(tenant_id, shop_id, id),
    CONSTRAINT chk_aftersale_log_operator CHECK (operator_type IN (1, 2, 3, 4))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '售后状态变更日志';


-- ------------------------------------------------------------
-- 15. outbox_message
-- Status convention aligned with Fulfill:
-- 0 pending 1 dispatching 2 dispatched 3 retry-waiting 4 dead-letter.
-- ------------------------------------------------------------
CREATE TABLE outbox_message
(
    id BIGINT NOT NULL COMMENT '消息记录ID',
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    event_id VARCHAR(64) NOT NULL COMMENT '全局事件ID',
    aggregate_type VARCHAR(32) NOT NULL COMMENT 'AFTERSALE',
    aggregate_id BIGINT NOT NULL COMMENT '售后聚合根ID',
    aggregate_no VARCHAR(64) NOT NULL COMMENT '售后单号快照',
    event_type VARCHAR(64) NOT NULL,
    event_version INT NOT NULL DEFAULT 1,
    payload JSON NOT NULL,
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0待发送 1发送中 2已发送 3待重试 4死信',
    retry_count INT NOT NULL DEFAULT 0,
    next_retry_at DATETIME(3) DEFAULT NULL,
    locked_until DATETIME(3) DEFAULT NULL,
    published_at DATETIME(3) DEFAULT NULL,
    last_error VARCHAR(1000) DEFAULT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_event_id(tenant_id, event_id),
    KEY idx_publish(status, next_retry_at, locked_until, created_at),
    KEY idx_aggregate(tenant_id, shop_id, aggregate_type, aggregate_id, created_at),
    CONSTRAINT chk_outbox_aggregate_type CHECK (aggregate_type = 'AFTERSALE'),
    CONSTRAINT chk_outbox_status CHECK (status IN (0, 1, 2, 3, 4)),
    CONSTRAINT chk_outbox_retry_count CHECK (retry_count >= 0),
    CONSTRAINT chk_outbox_event_version CHECK (event_version > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '售后事务消息发件箱';


-- ============================================================
-- Application transaction requirements (not expressible by DDL)
--
-- 1. Apply:
--    Validate Trade order ownership, order-item quantities and payment state
--    through Trade APIs/events. Snapshot product/SKU/price/discount/payable
--    values from Trade order items. Do not query current Product prices.
--
-- 2. Quantity reservation:
--    Lock the relevant Trade order item through a Trade command/API and
--    enforce cumulative approved/refunding/refunded quantities across all
--    active aftersales. Aftersale-local CHECK constraints cannot prevent
--    concurrent applications across different aftersale_order rows.
--
-- 3. Return parcels:
--    Lock aftersale_item before adding a return_shipment_item. Sum all
--    non-cancelled return parcel quantities and ensure they do not exceed
--    approved_qty. Do not use logistics signed status as inspection success.
--
-- 4. Inspection:
--    V1 rule: returned goods must be inspected. Only accepted_qty may trigger
--    Inventory inbound. Rejected quantity must not enter sellable stock.
--    Lock aftersale_item and inspection rows while updating cumulative counts.
--
-- 5. Refund:
--    Create Trade refund_order/refund_order_item through Trade API with a
--    stable idempotency key. Aftersale tables only map those external IDs.
--    Trade owns refund amount/quantity accounting and coordinates Pay.
--
-- 6. Inventory:
--    Inventory stock_operation.operation_no is the external operation number.
--    Aftersale.shop_id is the business shop; stock_owner_shop_id is the
--    Inventory stock owner (0=tenant-shared, >0=shop-owned). Validate warehouse
--    binding and ownership through Inventory APIs.
--
-- 7. Outbox:
--    Update aftersale aggregate + insert outbox_message in one local DB
--    transaction. Consumers must be idempotent; use event_id as message ID.
--
-- 8. Cross-row checks:
--    MySQL CHECK cannot validate SUM across multiple return parcels or
--    multiple aftersale applications. Enforce those limits with transactional
--    row locks and authoritative Trade/Inventory APIs.
-- ============================================================
