-- KEMALL Product Service V1 schema
-- MySQL 8.0+ | platform + shop category unified, SPU-category many-to-many
-- SKU spec_hash: application computes SHA-256 over canonicalized spec JSON; no-spec SKU uses {} and its hash.
-- spec_json default uses JSON_OBJECT() (MySQL 8.0.13+ expression default).
CREATE DATABASE IF NOT EXISTS product_db DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE product_db;

CREATE TABLE product_category
(
    id            BIGINT           NOT NULL COMMENT 'Category ID, application-generated',
    category_type TINYINT          NOT NULL COMMENT '1=platform, 2=shop',
    tenant_id     BIGINT           NOT NULL DEFAULT 0 COMMENT 'Platform uses 0',
    shop_id       BIGINT           NOT NULL DEFAULT 0 COMMENT 'Platform uses 0',
    parent_id     BIGINT           NOT NULL DEFAULT 0 COMMENT 'Root=0',
    category_code VARCHAR(64)      NOT NULL,
    category_name VARCHAR(128)     NOT NULL,
    level         TINYINT UNSIGNED NOT NULL DEFAULT 1,
    path          VARCHAR(1024)    NOT NULL DEFAULT '',
    icon          VARCHAR(512)              DEFAULT NULL,
    sort_no       INT              NOT NULL DEFAULT 0,
    status        TINYINT          NOT NULL DEFAULT 1 COMMENT '1=enabled, 0=disabled',
    description   VARCHAR(512)              DEFAULT NULL,
    deleted       TINYINT          NOT NULL DEFAULT 0,
    created_at    DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_category_scope_code (category_type, tenant_id, shop_id, category_code),
    KEY idx_category_parent (category_type, tenant_id, shop_id, parent_id, status, sort_no),
    KEY idx_category_path (category_type, tenant_id, shop_id, path(191)),
    KEY idx_category_status (category_type, tenant_id, shop_id, status, deleted),
    CONSTRAINT chk_category_type CHECK (category_type IN (1, 2)),
    CONSTRAINT chk_category_scope CHECK ((category_type = 1 AND tenant_id = 0 AND shop_id = 0) OR
                                         (category_type = 2 AND tenant_id > 0 AND shop_id > 0))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='Unified platform/shop categories';

CREATE TABLE product_brand
(
    id                BIGINT       NOT NULL,
    brand_scope       TINYINT      NOT NULL DEFAULT 1 COMMENT '1=platform, 2=tenant',
    tenant_id         BIGINT       NOT NULL DEFAULT 0,
    shop_id           BIGINT       NOT NULL DEFAULT 0 COMMENT 'Tenant brand currently shop_id=0',
    brand_code        VARCHAR(64)  NOT NULL,
    brand_name        VARCHAR(128) NOT NULL,
    brand_logo        VARCHAR(512)          DEFAULT NULL,
    brand_description VARCHAR(512)          DEFAULT NULL,
    status            TINYINT      NOT NULL DEFAULT 1,
    deleted           TINYINT      NOT NULL DEFAULT 0,
    created_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_brand_scope_code (brand_scope, tenant_id, brand_code),
    UNIQUE KEY uk_brand_scope_name (brand_scope, tenant_id, brand_name),
    KEY idx_brand_status (brand_scope, tenant_id, status, deleted),
    CONSTRAINT chk_brand_scope CHECK ((brand_scope = 1 AND tenant_id = 0 AND shop_id = 0) OR
                                      (brand_scope = 2 AND tenant_id > 0 AND shop_id = 0))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='Product brands';

CREATE TABLE product_spu
(
    id             BIGINT       NOT NULL,
    tenant_id      BIGINT       NOT NULL,
    shop_id        BIGINT       NOT NULL,
    spu_code       VARCHAR(64)  NOT NULL,
    spu_name       VARCHAR(256) NOT NULL,
    subtitle       VARCHAR(512)          DEFAULT NULL,
    brand_id       BIGINT                DEFAULT NULL,
    main_image     VARCHAR(512)          DEFAULT NULL,
    description    TEXT                  DEFAULT NULL,
    detail_content LONGTEXT              DEFAULT NULL COMMENT 'Rich detail HTML/JSON',
    product_status TINYINT      NOT NULL DEFAULT 0 COMMENT '0=draft,1=on shelf,2=off shelf',
    version        INT UNSIGNED NOT NULL DEFAULT 0 COMMENT 'Optimistic locking version',
    published_at   DATETIME              DEFAULT NULL,
    deleted        TINYINT      NOT NULL DEFAULT 0,
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_spu_shop_code (tenant_id, shop_id, spu_code),
    KEY idx_spu_shop_status (tenant_id, shop_id, product_status, deleted, updated_at),
    KEY idx_spu_brand (tenant_id, shop_id, brand_id),
    CONSTRAINT chk_spu_status CHECK (product_status IN (0, 1, 2))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='Product SPU';

CREATE TABLE product_spu_category
(
    id            BIGINT   NOT NULL,
    spu_id        BIGINT   NOT NULL,
    category_id   BIGINT   NOT NULL,
    category_type TINYINT  NOT NULL COMMENT '1=platform,2=shop (denormalized)',
    tenant_id     BIGINT   NOT NULL COMMENT 'SPU所属租户ID',
    shop_id       BIGINT   NOT NULL COMMENT 'SPU所属店铺ID',
    sort_no       INT      NOT NULL DEFAULT 0,
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_spu_category (spu_id, category_id),
    KEY idx_category_spu (tenant_id, shop_id, category_id, spu_id),
    KEY idx_spu_category_type (tenant_id, shop_id, spu_id, category_type),
    CONSTRAINT chk_spu_category_type CHECK (category_type IN (1, 2))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='SPU-category relation; one platform category and multiple shop categories enforced by service';

CREATE TABLE product_sku
(
    id           BIGINT      NOT NULL,
    tenant_id    BIGINT      NOT NULL,
    shop_id      BIGINT      NOT NULL,
    spu_id       BIGINT      NOT NULL,
    sku_code     VARCHAR(64) NOT NULL,
    sku_name     VARCHAR(256)         DEFAULT NULL,
    barcode      VARCHAR(64)          DEFAULT NULL,
    spec_json    JSON        NOT NULL DEFAULT (JSON_OBJECT()),
    spec_hash    VARCHAR(64) NOT NULL,
    sale_price   BIGINT      NOT NULL COMMENT 'Minor currency unit',
    market_price BIGINT               DEFAULT NULL COMMENT 'Minor currency unit',
    cost_price   BIGINT               DEFAULT NULL COMMENT 'Minor currency unit, access restricted',
    currency     CHAR(3)     NOT NULL DEFAULT 'TWD',
    weight_gram  INT                  DEFAULT NULL,
    status       TINYINT     NOT NULL DEFAULT 1 COMMENT '1=enabled,0=disabled',
    deleted      TINYINT     NOT NULL DEFAULT 0,
    created_at   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sku_shop_code (tenant_id, shop_id, sku_code),
    UNIQUE KEY uk_sku_spec_hash (tenant_id, shop_id, spu_id, spec_hash),
    KEY idx_sku_spu (tenant_id, shop_id, spu_id, status, deleted),
    KEY idx_sku_barcode (tenant_id, shop_id, barcode),
    CONSTRAINT chk_sku_price CHECK (sale_price >= 0 AND (market_price IS NULL OR market_price >= 0) AND
                                    (cost_price IS NULL OR cost_price >= 0)),
    CONSTRAINT chk_sku_status CHECK (status IN (0, 1))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='Product SKU';

CREATE TABLE product_attribute
(
    id              BIGINT       NOT NULL,
    attribute_scope TINYINT      NOT NULL DEFAULT 1 COMMENT '1=platform, 2=shop',
    tenant_id       BIGINT       NOT NULL DEFAULT 0,
    shop_id         BIGINT       NOT NULL DEFAULT 0,
    attribute_code  VARCHAR(64)  NOT NULL,
    attribute_name  VARCHAR(128) NOT NULL,
    input_type      TINYINT      NOT NULL COMMENT '1=text,2=number,3=select,4=multi-select,5=boolean',
    options_json    JSON                  DEFAULT NULL,
    required        TINYINT      NOT NULL DEFAULT 0,
    searchable      TINYINT      NOT NULL DEFAULT 0,
    filterable      TINYINT      NOT NULL DEFAULT 0,
    status          TINYINT      NOT NULL DEFAULT 1,
    deleted         TINYINT      NOT NULL DEFAULT 0,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_attribute_scope_code
        (attribute_scope, tenant_id, shop_id, attribute_code),
    KEY idx_attribute_scope_status
        (attribute_scope, tenant_id, shop_id, status, deleted),
    CONSTRAINT chk_attribute_scope CHECK (
        (attribute_scope = 1 AND tenant_id = 0 AND shop_id = 0)
            OR
        (attribute_scope = 2 AND tenant_id > 0 AND shop_id > 0)
        ),
    CONSTRAINT chk_attribute_input_type CHECK (
        input_type IN (1, 2, 3, 4, 5)
        )
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
    COMMENT ='Platform and shop product attribute definitions';

CREATE TABLE product_category_attribute
(
    id           BIGINT   NOT NULL,
    category_id  BIGINT   NOT NULL,
    attribute_id BIGINT   NOT NULL,
    sort_no      INT      NOT NULL DEFAULT 0,
    created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_category_attribute (category_id, attribute_id),
    KEY idx_attribute_category (attribute_id, category_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='Category-attribute links';

CREATE TABLE product_spu_attribute_value
(
    id           BIGINT   NOT NULL,
    tenant_id    BIGINT   NOT NULL,
    shop_id      BIGINT   NOT NULL,
    spu_id       BIGINT   NOT NULL,
    attribute_id BIGINT   NOT NULL,
    value_json   JSON     NOT NULL,
    created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_spu_attribute (spu_id, attribute_id),
    KEY idx_spu_attribute_value (tenant_id, shop_id, spu_id, attribute_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='SPU attribute values';

CREATE TABLE product_specification
(
    id         BIGINT       NOT NULL,
    tenant_id  BIGINT       NOT NULL,
    shop_id    BIGINT       NOT NULL,
    spu_id     BIGINT       NOT NULL,
    spec_code  VARCHAR(64)  NOT NULL,
    spec_name  VARCHAR(128) NOT NULL,
    sort_no    INT          NOT NULL DEFAULT 0,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_spu_spec_code (tenant_id, shop_id, spu_id, spec_code),
    KEY idx_spec_spu (tenant_id, shop_id, spu_id, sort_no)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='SPU sale spec axes';

CREATE TABLE product_specification_value
(
    id               BIGINT       NOT NULL,
    tenant_id        BIGINT       NOT NULL,
    shop_id          BIGINT       NOT NULL,
    spu_id           BIGINT       NOT NULL,
    specification_id BIGINT       NOT NULL,
    value_code       VARCHAR(64)  NOT NULL,
    value_name       VARCHAR(128) NOT NULL,
    sort_no          INT          NOT NULL DEFAULT 0,
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_spec_value_code (tenant_id, shop_id, specification_id, value_code),
    KEY idx_spec_value_spu (tenant_id, shop_id, spu_id, specification_id, sort_no)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='Sale specification values';

CREATE TABLE product_sku_specification
(
    id                     BIGINT   NOT NULL,
    tenant_id              BIGINT   NOT NULL,
    shop_id                BIGINT   NOT NULL,
    spu_id                 BIGINT   NOT NULL,
    sku_id                 BIGINT   NOT NULL,
    specification_id       BIGINT   NOT NULL,
    specification_value_id BIGINT   NOT NULL,
    created_at             DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sku_spec_value (sku_id, specification_id),
    KEY idx_spu_spec_value (tenant_id, shop_id, spu_id, specification_id, specification_value_id),
    KEY idx_sku_spec (tenant_id, shop_id, sku_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='SKU sale spec-value links';

CREATE TABLE product_media
(
    id            BIGINT        NOT NULL,
    tenant_id     BIGINT        NOT NULL,
    shop_id       BIGINT        NOT NULL,
    spu_id        BIGINT        NOT NULL,
    sku_id        BIGINT                 DEFAULT NULL,
    media_type    TINYINT       NOT NULL COMMENT '1=image,2=video',
    media_usage   TINYINT       NOT NULL COMMENT '1=main,2=gallery,3=detail,4=sku',
    media_url     VARCHAR(1024) NOT NULL,
    thumbnail_url VARCHAR(1024)          DEFAULT NULL,
    sort_no       INT           NOT NULL DEFAULT 0,
    deleted       TINYINT       NOT NULL DEFAULT 0,
    created_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_media_spu (tenant_id, shop_id, spu_id, media_usage, deleted, sort_no),
    KEY idx_media_sku (tenant_id, shop_id, sku_id, media_usage, deleted, sort_no),
    CONSTRAINT chk_media_type CHECK (media_type IN (1, 2)),
    CONSTRAINT chk_media_usage CHECK (media_usage IN (1, 2, 3, 4))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='Product media assets';
CREATE TABLE product_sync_version
(
    spu_id     BIGINT UNSIGNED NOT NULL COMMENT 'SPU ID',
    tenant_id  BIGINT UNSIGNED NOT NULL,
    shop_id    BIGINT UNSIGNED NOT NULL,
    version    BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '同步版本，单调递增',
    updated_at DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (spu_id),
    KEY idx_sync_version_scope (tenant_id, shop_id)
) ENGINE = InnoDB COMMENT ='商品同步版本（ES 投影事件源）';