-- E-commerce SaaS reference schema v2
-- MySQL 8.0 / InnoDB / utf8mb4
-- Standalone database file; IDs are application-generated.
-- No cross-database foreign keys. Money uses BIGINT minor units.
CREATE DATABASE
    IF NOT EXISTS iam_db CHARACTER
    SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE iam_db;
CREATE TABLE tenant
(
    id          BIGINT PRIMARY KEY,
    tenant_code VARCHAR(64)  NOT NULL,
    tenant_name VARCHAR(128) NOT NULL,
    plan_code   VARCHAR(64),
    STATUS      TINYINT      NOT NULL DEFAULT 1 COMMENT '1 active 2 frozen 3 closed',
    expires_at  DATETIME(3),
    created_at  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at  DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_tenant_code (tenant_code),
    KEY idx_tenant_status (STATUS)
) ENGINE = InnoDB COMMENT = '租户';
CREATE TABLE shop
(
    id         BIGINT PRIMARY KEY,
    tenant_id  BIGINT       NOT NULL,
    shop_code  VARCHAR(64)  NOT NULL,
    shop_name  VARCHAR(128) NOT NULL,
    logo_url   VARCHAR(512),
    STATUS     TINYINT      NOT NULL DEFAULT 1,
    timezone   VARCHAR(64)  NOT NULL DEFAULT 'Asia/Shanghai',
    created_at DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_tenant_shop (tenant_id, shop_code),
    KEY idx_tenant_status (tenant_id, STATUS)
) ENGINE = InnoDB COMMENT = '店铺';
CREATE TABLE sys_user
(
    id            BIGINT PRIMARY KEY,
    username      VARCHAR(64)  NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    nickname      VARCHAR(64),
    avatar_url    VARCHAR(512),
    STATUS        TINYINT      NOT NULL DEFAULT 1,
    last_login_at DATETIME(3),
    created_at    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_username (username)
) ENGINE = InnoDB COMMENT = '全局身份账号';
CREATE TABLE user_identity
(
    id             BIGINT PRIMARY KEY,
    user_id        BIGINT       NOT NULL,
    identity_type  VARCHAR(24)  NOT NULL COMMENT 'MOBILE EMAIL WECHAT_OPENID etc',
    identity_value VARCHAR(191) NOT NULL,
    verified_at    DATETIME(3),
    created_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_identity (identity_type, identity_value),
    KEY idx_identity_user (user_id)
) ENGINE = InnoDB COMMENT = '登录身份绑定';
CREATE TABLE tenant_member
(
    id          BIGINT PRIMARY KEY,
    tenant_id   BIGINT      NOT NULL,
    shop_id     BIGINT      NOT NULL DEFAULT 0 COMMENT '0 tenant scope',
    user_id     BIGINT      NOT NULL,
    member_type TINYINT     NOT NULL COMMENT '1 buyer 2 staff 3 tenant admin',
    STATUS      TINYINT     NOT NULL DEFAULT 1,
    joined_at   DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at  DATETIME(3),
    UNIQUE KEY uk_member (tenant_id, shop_id, user_id),
    KEY idx_user (user_id),
    KEY idx_tenant_status (tenant_id, STATUS)
) ENGINE = InnoDB COMMENT = '租户/店铺成员';
CREATE TABLE sys_role
(
    id         BIGINT PRIMARY KEY,
    tenant_id  BIGINT      NOT NULL DEFAULT 0,
    role_code  VARCHAR(64) NOT NULL,
    role_name  VARCHAR(64) NOT NULL,
    scope_type TINYINT     NOT NULL DEFAULT 1 COMMENT '0 platform 1 tenant 2 shop',
    STATUS     TINYINT     NOT NULL DEFAULT 1,
    UNIQUE KEY uk_role (tenant_id, scope_type, role_code)
) ENGINE = InnoDB COMMENT = '角色';
CREATE TABLE platform_member
(
    id         BIGINT PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    STATUS     TINYINT     NOT NULL DEFAULT 1 COMMENT '1 active 2 disabled',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_platform_user (user_id),
    KEY idx_platform_status (STATUS)
) ENGINE = InnoDB COMMENT = '平台管理员成员';
CREATE TABLE platform_member_role
(
    id                 BIGINT PRIMARY KEY,
    platform_member_id BIGINT      NOT NULL,
    role_id            BIGINT      NOT NULL,
    created_at         DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_platform_member_role (platform_member_id, role_id),
    KEY idx_platform_role (role_id)
) ENGINE = InnoDB COMMENT = '平台成员角色';
CREATE TABLE sys_permission
(
    id        BIGINT PRIMARY KEY,
    perm_code VARCHAR(128) NOT NULL,
    perm_name VARCHAR(128) NOT NULL,
    perm_type TINYINT      NOT NULL DEFAULT 1,
    UNIQUE KEY uk_perm_code (perm_code)
) ENGINE = InnoDB COMMENT = '权限字典';
CREATE TABLE member_role
(
    id        BIGINT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    member_id BIGINT NOT NULL,
    role_id   BIGINT NOT NULL,
    UNIQUE KEY uk_member_role (tenant_id, member_id, role_id),
    KEY idx_role (role_id)
) ENGINE = InnoDB COMMENT = '成员角色';
CREATE TABLE role_permission
(
    id            BIGINT PRIMARY KEY,
    role_id       BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    UNIQUE KEY uk_role_perm (role_id, permission_id)
) ENGINE = InnoDB COMMENT = '角色权限';
CREATE TABLE user_address
(
    id              BIGINT PRIMARY KEY,
    user_id         BIGINT       NOT NULL,
    receiver_name   VARCHAR(64)  NOT NULL,
    receiver_mobile VARCHAR(32)  NOT NULL,
    country_code    CHAR(2)      NOT NULL DEFAULT 'CN',
    province        VARCHAR(64),
    city            VARCHAR(64),
    district        VARCHAR(64),
    address_line    VARCHAR(255) NOT NULL,
    postal_code     VARCHAR(16),
    is_default      TINYINT      NOT NULL DEFAULT 0,
    created_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    KEY idx_user (user_id)
) ENGINE = InnoDB COMMENT = '用户收货地址';
CREATE TABLE IF NOT EXISTS customer
(
    id         BIGINT PRIMARY KEY,
    user_id    BIGINT      NOT NULL COMMENT '全局账号 ID（sys_user.id）',
    status     TINYINT     NOT NULL DEFAULT 1 COMMENT '1 active 2 disabled',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3),
    UNIQUE KEY uk_customer_user (user_id),
    KEY idx_customer_status (status)
) ENGINE = InnoDB COMMENT = '消费者身份';
-- ========================== PRODUCT ==========================
-- 平台角色约定：sys_role.tenant_id=0 且 scope_type=0；
-- 平台授权只通过 platform_member_role 关联，不通过 tenant_member/member_role 授权。
-- 应用层需校验 platform_member_role.role_id 对应的角色满足上述平台角色约定。