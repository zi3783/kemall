-- ============================================================
-- Seata TCC fence 日志表（marketing_db）
-- 用于营销权益锁定分支的空回滚、悬挂、二阶段重试幂等
-- 与 trade_db 中的 tcc_fence_log 结构保持一致
-- ============================================================
CREATE TABLE IF NOT EXISTS tcc_fence_log
(
    xid          VARCHAR(128) NOT NULL COMMENT '全局事务ID',
    branch_id    BIGINT NOT NULL COMMENT '分支事务ID',
    action_name  VARCHAR(64) NOT NULL COMMENT 'TCC Action 名称',
    status       TINYINT NOT NULL COMMENT '1初始化 2已提交 3已回滚 4悬挂',
    gmt_create   DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3),
    gmt_modified DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP (3) ON UPDATE CURRENT_TIMESTAMP (3),
    PRIMARY KEY (xid, branch_id),
    KEY idx_gmt_modified (gmt_modified),
    KEY idx_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = 'Seata TCC fence 日志';
