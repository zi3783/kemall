ALTER TABLE order_payment_record DROP INDEX uk_payment_no;
ALTER TABLE order_payment_record DROP COLUMN last_refund_no;

ALTER TABLE trade_order_item ADD COLUMN refunding_quantity BIGINT NOT NULL DEFAULT 0 COMMENT '退款处理中数量' AFTER refunded_quantity, ADD COLUMN refunding_amount BIGINT NOT NULL DEFAULT 0 COMMENT '退款处理中金额' AFTER refunded_amount, ADD CONSTRAINT chk_item_refund_qty CHECK (refunded_quantity >= 0 AND refunding_quantity >= 0 AND refunded_quantity + refunding_quantity <= quantity), ADD CONSTRAINT chk_item_refund_amount CHECK (refunded_amount >= 0 AND refunding_amount >= 0 AND refunded_amount + refunding_amount <= payable_amount);

ALTER TABLE trade_order ADD COLUMN refunding_amount BIGINT NOT NULL DEFAULT 0 COMMENT '退款处理中金额' AFTER refunded_amount, ADD CONSTRAINT chk_order_refund_amount CHECK (refunded_amount >= 0 AND refunding_amount >= 0 AND refunded_amount + refunding_amount <= paid_amount);

ALTER TABLE trade_order_group ADD COLUMN refunding_amount BIGINT NOT NULL DEFAULT 0 COMMENT '退款处理中金额' AFTER refunded_amount, ADD CONSTRAINT chk_group_refund_amount CHECK (refunded_amount >= 0 AND refunding_amount >= 0 AND refunded_amount + refunding_amount <= paid_amount);

ALTER TABLE order_payment_record ADD COLUMN refunding_amount BIGINT NOT NULL DEFAULT 0 COMMENT '退款处理中金额' AFTER refunded_amount, ADD UNIQUE KEY uk_payment_record_ref(tenant_id, shop_id, order_id, id), ADD CONSTRAINT chk_payment_record_refund_amount CHECK (payment_amount >= 0 AND paid_amount >= 0 AND refunded_amount >= 0 AND refunding_amount >= 0 AND refunded_amount + refunding_amount <= paid_amount);


CREATE TABLE refund_order
(
    id BIGINT NOT NULL,
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    order_payment_record_id BIGINT NOT NULL COMMENT 'Trade订单支付记录ID',
    refund_no VARCHAR(64) NOT NULL COMMENT 'Trade退款业务单号',
    pay_refund_no VARCHAR(64) NULL COMMENT 'Pay服务退款单号，仅作跨服务引用',
    user_id BIGINT NOT NULL,
    refund_type TINYINT NOT NULL DEFAULT 1 COMMENT '1商品部分退款2订单全额退款3订单取消退款',
    refund_amount BIGINT NOT NULL,
    currency CHAR(3) NOT NULL DEFAULT 'CNY',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '0申请中1审核通过2退款处理中3退款成功4退款失败5已关闭',
    reason_type TINYINT NULL,
    reason VARCHAR(500) NULL,
    request_hash CHAR(64) NOT NULL COMMENT '退款请求摘要，用于幂等参数校验',
    applied_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    completed_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY(id),
    UNIQUE KEY uk_refund_no(tenant_id, refund_no),
    UNIQUE KEY uk_pay_refund_no(tenant_id, pay_refund_no),
    KEY idx_refund_order(tenant_id, shop_id, order_id, created_at),
    KEY idx_refund_payment_record(tenant_id, order_payment_record_id, created_at),
    KEY idx_refund_status(tenant_id, status, updated_at),
    CONSTRAINT fk_refund_order FOREIGN KEY(tenant_id, shop_id, order_id) REFERENCES trade_order(tenant_id, shop_id, id),
    CONSTRAINT fk_refund_payment_record FOREIGN KEY(tenant_id, shop_id, order_id, order_payment_record_id) REFERENCES order_payment_record(tenant_id, shop_id, order_id, id),
    CONSTRAINT chk_refund_order_amount CHECK (refund_amount > 0),
    CONSTRAINT chk_refund_order_type CHECK (refund_type IN (1, 2, 3)),
    CONSTRAINT chk_refund_order_status CHECK (status IN (0, 1, 2, 3, 4, 5))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '订单退款业务单';

CREATE TABLE refund_order_item
(
    id BIGINT NOT NULL,
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    refund_order_id BIGINT NOT NULL COMMENT 'Trade退款单ID',
    order_item_id BIGINT NOT NULL COMMENT '原订单商品明细ID',
    sku_id BIGINT NOT NULL,
    product_name VARCHAR(255) NOT NULL,
    sku_name VARCHAR(255) NOT NULL,
    refund_quantity BIGINT NOT NULL COMMENT '本次申请退款数量',
    unit_price BIGINT NOT NULL COMMENT '原始成交单价',
    original_amount BIGINT NOT NULL COMMENT '原商品金额',
    discount_amount BIGINT NOT NULL DEFAULT 0 COMMENT '本次退款分摊优惠金额',
    refund_amount BIGINT NOT NULL COMMENT '本次商品实际退款金额',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_refund_order_item(tenant_id, refund_order_id, order_item_id),
    KEY idx_refund_item_order(tenant_id, shop_id, order_id),
    KEY idx_refund_item_original(tenant_id, order_item_id),
    CONSTRAINT fk_refund_item_order FOREIGN KEY(tenant_id, shop_id, order_id) REFERENCES trade_order(tenant_id, shop_id, id),
    CONSTRAINT fk_refund_item_refund FOREIGN KEY(refund_order_id) REFERENCES refund_order(id),
    CONSTRAINT fk_refund_item_original FOREIGN KEY(order_item_id) REFERENCES trade_order_item(id),
    CONSTRAINT chk_refund_item_quantity CHECK (refund_quantity > 0),
    CONSTRAINT chk_refund_item_amount CHECK (unit_price >= 0 AND original_amount >= 0 AND discount_amount >= 0 AND refund_amount > 0 AND refund_amount <= original_amount)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '订单退款商品明细';

ALTER TABLE refund_order
    ADD COLUMN idempotency_key VARCHAR(128) NOT NULL
    COMMENT '退款业务请求幂等键' AFTER request_hash,
    ADD UNIQUE KEY uk_refund_idempotency(
    tenant_id,
    idempotency_key
    );

ALTER TABLE outbox_message
    DROP CHECK chk_outbox_aggregate,
    DROP CHECK chk_outbox_scope,
    ADD CONSTRAINT chk_outbox_aggregate
    CHECK (aggregate_type IN ('ORDER_GROUP', 'ORDER', 'REFUND')),
    ADD CONSTRAINT chk_outbox_scope
    CHECK (
    (aggregate_type = 'ORDER_GROUP' AND shop_id = 0)
    OR
    (aggregate_type IN ('ORDER', 'REFUND') AND shop_id > 0)
    );

-- 支付记录扩展：8 支付单创建中（下单 Confirm 同事务写占位记录，消除创建/关单竞态）
ALTER TABLE order_payment_record
    DROP CHECK chk_payment_status,
    ADD CONSTRAINT chk_payment_status
    CHECK (payment_status IN (0, 1, 2, 3, 4, 5, 6, 7, 8)),
    MODIFY COLUMN payment_status TINYINT NOT NULL DEFAULT 0 COMMENT '0待支付1支付中2成功3关闭4失败5退款中6部分退款7已退款8支付单创建中';

-- 订单收货地址快照（下单固化，发货只读快照）
CREATE TABLE IF NOT EXISTS order_receiver
(
    id             BIGINT       NOT NULL COMMENT '主键',
    tenant_id      BIGINT       NOT NULL COMMENT '租户ID',
    shop_id        BIGINT       NOT NULL COMMENT '店铺ID',
    order_id       BIGINT       NOT NULL COMMENT '订单ID',
    receiver_name  VARCHAR(100) NOT NULL COMMENT '收货人',
    receiver_phone VARCHAR(32)  NOT NULL COMMENT '收货电话',
    country        VARCHAR(64)  DEFAULT NULL COMMENT '国家/地区',
    state          VARCHAR(100) DEFAULT NULL COMMENT '省/州',
    city           VARCHAR(100) DEFAULT NULL COMMENT '城市',
    district       VARCHAR(100) DEFAULT NULL COMMENT '区县',
    address        VARCHAR(500) NOT NULL COMMENT '详细地址',
    postal_code    VARCHAR(32)  DEFAULT NULL COMMENT '邮编',
    created_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    updated_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    deleted        TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否1是',
    PRIMARY KEY(id),
    UNIQUE KEY uk_tenant_order (tenant_id, order_id),
    KEY idx_tenant_shop_order (tenant_id, shop_id, order_id),
    CONSTRAINT fk_order_receiver_order FOREIGN KEY(tenant_id, shop_id, order_id) REFERENCES trade_order(tenant_id, shop_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '订单收货地址快照';

-- =============================================================================
-- 售后支撑（aftersale-service）：明细售后占用记账 + 预留记录表
-- =============================================================================

-- 明细售后占用数量：active 售后单已预留、未进入退款的数量（售后 RPC 预留/释放维护）
ALTER TABLE trade_order_item
    ADD COLUMN after_sale_locked_qty BIGINT NOT NULL DEFAULT 0
    COMMENT '售后占用数量（active售后单预留，未进退款）' AFTER refunding_quantity,
    ADD CONSTRAINT chk_item_aftersale_qty
    CHECK (after_sale_locked_qty >= 0 AND after_sale_locked_qty + refunded_quantity + refunding_quantity <= quantity);

-- 售后数量预留记录：同一售后单同一明细一条（uk），request_hash 用于同键异参裁决
CREATE TABLE after_sale_lock
(
    id BIGINT NOT NULL,
    tenant_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    order_no VARCHAR(64) NOT NULL COMMENT '订单号冗余（释放时定位订单）',
    order_item_id BIGINT NOT NULL,
    aftersale_no VARCHAR(64) NOT NULL COMMENT '售后单号（预留业务身份）',
    locked_qty BIGINT NOT NULL COMMENT '本次预留数量',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1占用 2已释放',
    request_hash CHAR(64) NOT NULL COMMENT '预留请求SHA-256摘要',
    locked_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    released_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    PRIMARY KEY(id),
    UNIQUE KEY uk_aftersale_item(tenant_id, aftersale_no, order_item_id),
    KEY idx_lock_order(tenant_id, shop_id, order_id, created_at),
    CONSTRAINT fk_lock_order FOREIGN KEY(tenant_id, shop_id, order_id) REFERENCES trade_order(tenant_id, shop_id, id),
    CONSTRAINT chk_lock_status CHECK (status IN (1, 2)),
    CONSTRAINT chk_lock_qty CHECK (locked_qty > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '售后数量预留记录';

-- =============================================================================
-- 营销结算试算（marketing-service）：下单只查询结算结果，不再试算
-- =============================================================================

-- 结算试算批次号：一张试算只能下一单，落库便于优惠追溯、对账与问题定位
ALTER TABLE trade_order
    ADD COLUMN marketing_calculation_no VARCHAR(64) NULL
    COMMENT '营销结算试算批次号（Marketing 服务引用）' AFTER deducted_at;

-- =============================================================================
-- 秒杀下单：订单来源标记与请求幂等键
-- =============================================================================

-- order_source：1 普通下单 2 秒杀下单
-- seckill_request_no：秒杀请求号，唯一键作为「不落 seckill_request 表」后的持久化防重依据
--   （MySQL 唯一键允许多个 NULL，普通订单不受影响）
ALTER TABLE trade_order
    ADD COLUMN order_source TINYINT NOT NULL DEFAULT 1 COMMENT '1普通 2秒杀' AFTER marketing_calculation_no,
    ADD COLUMN seckill_request_no VARCHAR(64) NULL COMMENT '秒杀请求号' AFTER order_source,
    ADD COLUMN seckill_activity_id BIGINT NULL COMMENT '秒杀活动ID' AFTER seckill_request_no,
    ADD COLUMN seckill_sku_id BIGINT NULL COMMENT '秒杀商品ID' AFTER seckill_activity_id,
    ADD UNIQUE KEY uk_seckill_request (tenant_id, seckill_request_no),
    ADD CONSTRAINT chk_order_source CHECK (order_source IN (1, 2));


