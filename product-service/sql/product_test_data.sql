-- =============================================================================
-- 商品服务测试数据（product_db）
-- =============================================================================
-- 前置：先执行 iam-service/sql/permission_test_data.sql
--       （本脚本引用其中的租户 9101/9102、店铺 9201/9202/9204）
--
-- 覆盖接口（经网关前缀 /api/product）：
--   /v1/platform/categories   平台分类 增删改查 + 树 + 排序 + 启停
--   /v1/shop/categories       商家分类 增删改查 + 树 + 排序 + 启停
--   /v1/platform/brands       平台品牌 增删改查 + 启停
--   /v1/tenant/brands         租户品牌 增删改查 + 启停
--   /v1/platform/attributes   平台属性 增删改查 + 启停
--   /v1/shop/attributes       店铺属性 增删改查 + 启停（列表含平台属性，只读）
--   /v1/shop/categories/{categoryId}/attributes  店铺分类属性模板
--   /v1/shop/spus/{spuId}/attributes             SPU 属性值 + 批量保存
--   /v1/shop/spus/{spuId}/specifications         规格维度 + 排序 + 组合生成
--   /v1/shop/spus/{spuId}/specifications/{specificationId}/values  规格值 + 排序
--   /v1/shop/spus/{spuId}/skus/{skuId}/specifications              SKU 规格绑定/查询
--   /v1/shop/spus/{spuId}/media                                  商品媒体增删改查 + 排序
--   /v1/shop/spus                                              SPU 增删改查 + 上下架 + 发布校验
--   /v1/shop/spus                                              SPU 列表（关键字/SKU 编码/时间范围/排序）+ 详情
--   /v1/platform/spus                                          平台商品列表 + 详情
--   /v1/shop/spus/{spuId}/categories                           SPU 分类关联 + 排序
--   /v1/shop/spus/{spuId}/skus                                 SKU 增删改查 + 启停
--   /v1/products/{spuId}、/v1/products/{spuId}/skus、/v1/products/categories/tree
--                                                              消费者商品详情（匿名）/SKU/平台分类树
--
-- 账号与空间（密码统一 Test@123456，详见 IAM 测试数据）：
--   platform_admin        平台空间      → 平台分类 / 平台品牌
--   alpha_tenant_admin    租户 9101 空间 → 租户品牌
--   alpha_shop_mgr        店铺 9101/9201 → 商家分类
--   beta_tenant_admin     租户 9102 空间 → 租户品牌（数据隔离）
--
-- 测试矩阵（预期结果）：
--   1. 平台分类树：GET /v1/platform/categories/tree
--      → 根节点 8001(数码)/8004(服饰,禁用)/8005(食品)，8001 下含 8002(手机)/8003(笔记本)
--   2. 商家分类树：alpha_shop_mgr 访问 shop 9201
--      → 根节点 8101(店铺数码)/8103(店铺家居)，8101 下含 8102(店铺手机)
--      → shop 9202 的 8111、租户 9102 的 8201 不可见
--   3. 编码唯一性（30014）：在平台新建 code=digital → 冲突
--      → 租户 9101 店铺 9201 新建 code=shop-digital → 冲突；店铺 9202 新建同 code → 成功
--   4. 名称唯一性（30010）：平台 8001 下新建 name=手机 → 冲突（同级）
--   5. 删除分类有子节点（30018）：删除 8001 → 冲突
--   6. 删除分类被商品引用（30019）：删除 8002 / 8102 → 冲突（SPU-TEST-001 引用）
--   7. 删除品牌被商品引用（30026）：删除 8401 / 8501 → 冲突
--   8. 品牌使用范围：tenant 9101 可用平台品牌 8301 与自身品牌 8401，
--      不可用租户 9102 品牌 8501（30027，由 SPU 关联时校验）
--   9. 数据隔离：beta_tenant_admin 读租户品牌列表只返回 8501；读 8401 详情 → 30023
--  10. 启停：8004(服饰) 初始禁用；8402(阿尔法家居) 初始禁用
--  11. 属性定义：
--      platform_admin 平台属性列表 7 条（8801-8807），8807 初始禁用
--      平台新建 code=color → 30033（同作用域编码冲突）
--      alpha_shop_mgr 店铺属性列表 = 平台 7 条 + 本店铺 2 条（8811/8812）
--      店铺新建 code=warranty → 30033；店铺 9204 建同 code → 成功（作用域隔离）
--  12. 选项校验：select 无选项 / 非 select 配选项 → 30034；选项值重复 → 30034
--  13. 店铺分类属性模板（alpha_shop_mgr，categoryId=8102）：
--      列表含 8801/8802/8803/8811；平台分类 8002 作为 categoryId → 30042
--      绑定他店铺属性 8821 → 30038；重复绑定 → 30044
--      移除必填 8801/8802 → 30046；排序未绑定属性 → 30043
--  14. SPU 属性值（alpha_shop_mgr，spu 8601，绑定店铺分类 8102）：
--      select 值不在选项 → 30055；number 传字符串 → 30054
--      批量保存缺必填 8802(材质) → 30056；重复属性 → 30057
--      填他店铺属性 8821 → 30038
--  15. 属性删除保护：8801 已绑定分类且有商品值 → 30036
--  16. 数据隔离：店铺 9204 访问 SPU 8601 → 30052；读 8811 详情 → 30032
--  17. 规格维度：草稿/下架商品允许新增规格（既有 SKU 需后续补绑）；
--      spu 8604 已有 9111(颜色)/9112(尺码)；新增 code=color → 30063，同名「颜色」→ 30064
--  18. 规格值：8604 的 9111 下 9211(black)/9212(white)，9112 下 9213(s)/9214(m)；
--      新增 code=black → 30073，同名「黑色」→ 30074；路径 9111 下操作 9213 → 30075
--  19. 规格组合：8604 组合生成 2×2=4 条（black/s、black/m、white/s、white/m）；
--      无规格商品 8603 → 单条空组合，specJson={}，哈希 44136fa3...aff8a
--  20. SKU 绑定：sku 9401 已绑 black/s，sku 9402 已绑 white/m；
--      把 black/s 绑到 9402 → 30083；缺维度 → 30084；绑他规格值 → 30085
--  21. 删除保护：删除 9101 → 30067（SKU 使用中）；删除 9201 → 30076
--  22. 媒体列表（spu 8601）：主图 1、轮播 2、详情 2（含视频）、SKU 图 1；已删除 9507 不可见
--  23. 媒体校验：usage=1 且 type=2 → 30099；usage=4 无 skuId → 30091；
--      skuId 用 9403 绑到 8601 → 30096；URL 无扩展名/扩展名不符 → 30097；
--      type=2 用 .jpg → 30097；域名白名单默认为空不拦截
--  24. 主图自动替换：新增 9601 为主图后，9501 被软删，主图仅剩 9601
--  25. SPU 基础：新增重复 spu_code=SPU-TEST-001 → 30103；修改携带旧 version → 30106；
--      8601 为上架状态，修改 brandId → 30132，仅改名称/描述 → 成功；删除 8601 → 30133
--  26. 分类关联：8604 保存平台分类 8002 + 商家分类 8102 → 成功；
--      关联禁用分类 8004 → 30125；关联他店铺分类 8111 → 30123；单独移除平台分类 → 30121；
--      8601 上架中变更分类 → 30122
--  27. 发布校验：8605 publish-check 17 项全过 → 上架成功，published_at 写入；
--      8604 无 SKU/分类/主图 → 多项失败，on-shelf → 30134 且 failures 含 SKU_EXISTS 等
--  28. 生命周期：8605 上架 → 下架 → 重新上架均成功；8604 草稿直接下架 → 30131
--  29. 上架后限制（8601 为上架状态）：新增/删除规格维度 → 30068；
--      新增或修改必填属性值 → 30060；批量保存中改动必填属性取值 → 30060；
--      非必填属性、商品名称/描述、主图与详情媒体 → 仍可修改
--  30. SKU 模块（SPU 8606 草稿态）：
--      列表默认 3 条，status=1 过滤 2 条（9421/9423），keyword=SKU-TEST-007 命中 9422；
--      新增 SKU 复用组合 9222+9223（白/S）→ 成功；重复编码 SKU-TEST-006 → 30203；
--      条码 BARCODE-DUP-001 → 30205；缺失规格维度 → 30084；重复组合黑/S → 30208；
--      修改 9421 改价 → 成功；清空成本价需 clearCostPrice=true；
--      无 cost:read 权限时 costPrice 一律 null；无 cost:update 提交成本价 → 30210；
--      删除 9422 → 成功（草稿）；8601 上架中删除其 SKU → 30211；8601 上架中改 SKU 规格 → 30209；
--      禁用/启用 9421 → 成功，status 非 0/1 → 30212
--  31. 后台查询（M9）：
--      alpha_shop_mgr 店铺 9201：GET /v1/shop/spus 默认 updatedAt desc；
--      skuCode=SKU-TEST-007 → 命中 8606；createdFrom 晚于 createdTo → 30302；
--      sortBy=price → 30301；status=9 → 30130；
--      platform_admin：GET /v1/platform/spus 返回全平台，tenantId=9101 过滤；
--      详情 8605 → 成功；alpha_shop_mgr 调平台查询 → 403（无 product:platform:spu:list）
--  32. 消费者接口（M10，匿名）：
--      GET /v1/products/8605 → 详情含 detailContent 富文本、images、attributes、specs、价格区间；
--      GET /v1/products/8605/skus → 仅启用 SKU；GET /v1/products/categories/tree → 平台启用分类树；
--      草稿/下架/不存在商品（8604、999999）→ 30401；搜索与补全走 search-service（ES）。
-- =============================================================================

USE product_db;

-- ============================ 0. 清理旧测试数据 ============================
DELETE FROM product_sync_version      WHERE spu_id BETWEEN 8601 AND 8699;
DELETE FROM product_media               WHERE id BETWEEN 9501 AND 9599;
DELETE FROM product_sku_specification   WHERE id BETWEEN 9301 AND 9399;
DELETE FROM product_sku                 WHERE id BETWEEN 9401 AND 9499;
DELETE FROM product_specification_value WHERE id BETWEEN 9201 AND 9299;
DELETE FROM product_specification       WHERE id BETWEEN 9101 AND 9199;
DELETE FROM product_spu_attribute_value WHERE id BETWEEN 9001 AND 9099;
DELETE FROM product_category_attribute  WHERE id BETWEEN 8901 AND 8999;
DELETE FROM product_attribute           WHERE id BETWEEN 8801 AND 8899;
DELETE FROM product_spu_category WHERE id BETWEEN 8701 AND 8799;
DELETE FROM product_spu          WHERE id BETWEEN 8601 AND 8699;
DELETE FROM product_brand        WHERE id BETWEEN 8301 AND 8599;
DELETE FROM product_category     WHERE id BETWEEN 8001 AND 8299;

-- ============================ 1. 平台分类（category_type=1） ============================
-- 8001 数码（根）
--   ├ 8002 手机
--   └ 8003 笔记本
-- 8004 服饰（根，禁用）
-- 8005 食品（根）
INSERT INTO product_category
(id, category_type, tenant_id, shop_id, parent_id, category_code, category_name,
 level, path, icon, sort_no, status, description)
VALUES
(8001, 1, 0, 0, 0,    'digital', '数码',   1, '0/8001/',       NULL, 1, 1, '平台数码类目'),
(8002, 1, 0, 0, 8001, 'phone',   '手机',   2, '0/8001/8002/',  NULL, 1, 1, '平台手机类目'),
(8003, 1, 0, 0, 8001, 'laptop',  '笔记本', 2, '0/8001/8003/',  NULL, 2, 1, '平台笔记本类目'),
(8004, 1, 0, 0, 0,    'apparel', '服饰',   1, '0/8004/',       NULL, 2, 0, '平台服饰类目（禁用）'),
(8005, 1, 0, 0, 0,    'food',    '食品',   1, '0/8005/',       NULL, 3, 1, '平台食品类目');

-- ============================ 2. 商家分类（category_type=2） ============================
-- 租户 9101 / 店铺 9201
-- 8101 店铺数码（根）
--   └ 8102 店铺手机
-- 8103 店铺家居（根）
-- 租户 9101 / 店铺 9202（用于同租户跨店铺隔离）
-- 8111 二店数码（与 9201 的 code 相同，验证唯一性包含 shop_id）
-- 租户 9102 / 店铺 9204（用于跨租户隔离）
-- 8201 贝塔数码（code 同样为 shop-digital）
INSERT INTO product_category
(id, category_type, tenant_id, shop_id, parent_id, category_code, category_name,
 level, path, icon, sort_no, status, description)
VALUES
(8101, 2, 9101, 9201, 0,    'shop-digital', '店铺数码', 1, '0/8101/',       NULL, 1, 1, '阿尔法旗舰店数码'),
(8102, 2, 9101, 9201, 8101, 'shop-phone',   '店铺手机', 2, '0/8101/8102/',  NULL, 1, 1, '阿尔法旗舰店手机'),
(8103, 2, 9101, 9201, 0,    'shop-home',    '店铺家居', 1, '0/8103/',       NULL, 2, 1, '阿尔法旗舰店家居家纺'),
(8111, 2, 9101, 9202, 0,    'shop-digital', '二店数码', 1, '0/8111/',       NULL, 1, 1, '阿尔法二店数码'),
(8201, 2, 9102, 9204, 0,    'shop-digital', '贝塔数码', 1, '0/8201/',       NULL, 1, 1, '贝塔店数码');

-- ============================ 3. 品牌 ============================
-- 平台品牌（brand_scope=1，tenant_id=0，shop_id=0）
-- 租户品牌（brand_scope=2，tenant_id>0，shop_id=0）
-- 8401 的 brand_code=apple 与平台品牌相同，验证唯一性包含 brand_scope
INSERT INTO product_brand
(id, brand_scope, tenant_id, shop_id, brand_code, brand_name,
 brand_logo, brand_description, status)
VALUES
(8301, 1, 0,    0, 'apple',     'Apple',     'https://cdn.test/brand/apple.png',   '平台苹果品牌',   1),
(8302, 1, 0,    0, 'samsung',   '三星',       'https://cdn.test/brand/samsung.png', '平台三星品牌',   1),
(8303, 1, 0,    0, 'legacy',    '停用品牌',    NULL,                                 '平台停用品牌',   0),
(8401, 2, 9101, 0, 'apple',     '阿尔法苹果',  'https://cdn.test/brand/alpha.png',   '租户 9101 自有品牌', 1),
(8402, 2, 9101, 0, 'alphahome', '阿尔法家居',  NULL,                                 '租户 9101 家居品牌（禁用）', 0),
(8501, 2, 9102, 0, 'betabrand', '贝塔品牌',    NULL,                                 '租户 9102 自有品牌', 1);

-- ============================ 4. SPU（用于校验品牌/分类删除保护） ============================
-- 仅最小字段，模拟"已被商品引用"场景；金额/规格等由后续里程碑补充
INSERT INTO product_spu
(id, tenant_id, shop_id, spu_code, spu_name, subtitle, brand_id, main_image,
 description, product_status, version, published_at, deleted)
VALUES
(8601, 9101, 9201, 'SPU-TEST-001', '阿尔法测试手机', '用于品牌/分类删除校验', 8401,
 NULL, '测试商品', 1, 0, '2026-11-01 10:00:00', 0),
(8602, 9102, 9204, 'SPU-TEST-001', '贝塔测试手机',   '用于品牌/分类删除校验', 8501,
 NULL, '测试商品', 0, 0, NULL, 0),
(8603, 9101, 9201, 'SPU-TEST-003', '阿尔法无规格商品', '用于无规格处理校验', NULL,
 NULL, '测试商品', 1, 0, '2026-11-01 10:00:00', 0),
(8604, 9101, 9201, 'SPU-TEST-004', '阿尔法规格维护商品', '用于规格增删改查校验，无 SKU', NULL,
 NULL, '测试商品', 0, 0, NULL, 0),
(8605, 9101, 9201, 'SPU-TEST-005', '阿尔法发布完整商品', '发布校验应全部通过', 8401,
 NULL, '测试商品', 0, 0, NULL, 0),
(8606, 9101, 9201, 'SPU-TEST-006', '阿尔法SKU维护商品', '用于SKU增删改查与规格绑定校验', NULL,
 NULL, '测试商品', 0, 0, NULL, 0);

-- ============================ 5. SPU-分类关联 ============================
-- 8601 同时绑定：平台分类 8002（手机） + 店铺分类 8102（店铺手机）
INSERT INTO product_spu_category
(id, spu_id, category_id, category_type, tenant_id, shop_id, sort_no)
VALUES
(8701, 8601, 8002, 1, 9101, 9201, 1),
(8702, 8601, 8102, 2, 9101, 9201, 1),
-- 8605 仅绑平台分类（无商家分类模板，必填属性校验自然通过），detail_content 由下方 UPDATE 补充
(8711, 8605, 8002, 1, 9101, 9201, 1);

UPDATE product_spu SET detail_content = '<p>完整商品详情</p>' WHERE id = 8605;

-- ============================ 6. 平台属性（attribute_scope=1） ============================
-- 平台属性全局共享，tenant_id=0，shop_id=0
INSERT INTO product_attribute
(id, attribute_scope, tenant_id, shop_id, attribute_code, attribute_name,
 input_type, options_json, required, searchable, filterable, status)
VALUES
(8801, 1, 0, 0, 'color',       '颜色',   3,
 '[{"value":"black","label":"黑色"},{"value":"white","label":"白色"}]', 1, 1, 1, 1),
(8802, 1, 0, 0, 'material',    '材质',   3,
 '[{"value":"cotton","label":"棉"},{"value":"polyester","label":"涤纶"}]', 1, 0, 0, 1),
(8803, 1, 0, 0, 'weight',      '重量(g)', 2, NULL, 0, 0, 1, 1),
(8804, 1, 0, 0, 'tags',        '标签',   4,
 '[{"value":"new","label":"新品"},{"value":"hot","label":"热卖"}]', 0, 0, 1, 1),
(8805, 1, 0, 0, 'is_original', '是否原创', 5, NULL, 0, 0, 0, 1),
(8806, 1, 0, 0, 'description', '商品描述', 1, NULL, 0, 1, 0, 1),
(8807, 1, 0, 0, 'legacy_attr', '停用属性', 1, NULL, 0, 0, 0, 0);

-- ============================ 7. 店铺属性（attribute_scope=2） ============================
-- 8811/8812 属于租户 9101 / 店铺 9201
-- 8821 属于租户 9102 / 店铺 9204，code 与 8811 相同，验证唯一性包含 shop_id
INSERT INTO product_attribute
(id, attribute_scope, tenant_id, shop_id, attribute_code, attribute_name,
 input_type, options_json, required, searchable, filterable, status)
VALUES
(8811, 2, 9101, 9201, 'warranty',  '店铺保修', 3,
 '[{"value":"1y","label":"一年保修"},{"value":"2y","label":"两年保修"}]', 0, 0, 0, 1),
(8812, 2, 9101, 9201, 'gift',      '店铺赠品', 4,
 '[{"value":"case","label":"手机壳"},{"value":"film","label":"贴膜"}]', 0, 0, 0, 1),
(8821, 2, 9102, 9204, 'warranty',  '贝塔保修', 3,
 '[{"value":"6m","label":"半年保修"}]', 0, 0, 0, 1);

-- ============================ 8. 店铺分类属性模板 ============================
-- 挂在店铺分类 8102（阿尔法旗舰店手机）上，混合平台属性与店铺属性
INSERT INTO product_category_attribute (id, category_id, attribute_id, sort_no) VALUES
(8901, 8102, 8801, 1),  -- 颜色（平台，必填）
(8902, 8102, 8802, 2),  -- 材质（平台，必填）
(8903, 8102, 8803, 3),  -- 重量（平台）
(8904, 8102, 8811, 4);  -- 店铺保修（本店铺属性）

-- ============================ 9. SPU 属性值 ============================
-- SPU 8601 绑定店铺分类 8102，必填属性 = 8801(颜色) + 8802(材质)
-- 故意不填 8802，用于批量保存"缺少必填属性值"（30056）校验
INSERT INTO product_spu_attribute_value (id, tenant_id, shop_id, spu_id, attribute_id, value_json) VALUES
(9001, 9101, 9201, 8601, 8801, '"black"'),
(9002, 9101, 9201, 8601, 8803, '200'),
(9003, 9101, 9201, 8601, 8811, '"1y"');


-- ============================ 10. 规格维度 ============================
-- 8601：已有 SKU 的商品，用于绑定/删除保护测试
-- 8604：无 SKU 的商品，用于规格维度增删改查测试
INSERT INTO product_specification (id, tenant_id, shop_id, spu_id, spec_code, spec_name, sort_no) VALUES
(9101, 9101, 9201, 8601, 'color', '颜色', 1),
(9102, 9101, 9201, 8601, 'size',  '尺码', 2),
(9111, 9101, 9201, 8604, 'color', '颜色', 1),
(9112, 9101, 9201, 8604, 'size',  '尺码', 2),
(9121, 9101, 9201, 8606, 'color', '颜色', 1),
(9122, 9101, 9201, 8606, 'size',  '尺码', 2);

-- ============================ 11. 规格值 ============================
INSERT INTO product_specification_value
(id, tenant_id, shop_id, spu_id, specification_id, value_code, value_name, sort_no)
VALUES
(9201, 9101, 9201, 8601, 9101, 'black', '黑色', 1),
(9202, 9101, 9201, 8601, 9101, 'white', '白色', 2),
(9203, 9101, 9201, 8601, 9102, 's',     'S',   1),
(9204, 9101, 9201, 8601, 9102, 'm',     'M',   2),
(9211, 9101, 9201, 8604, 9111, 'black', '黑色', 1),
(9212, 9101, 9201, 8604, 9111, 'white', '白色', 2),
(9213, 9101, 9201, 8604, 9112, 's',     'S',   1),
(9214, 9101, 9201, 8604, 9112, 'm',     'M',   2),
(9221, 9101, 9201, 8606, 9121, 'black', '黑色', 1),
(9222, 9101, 9201, 8606, 9121, 'white', '白色', 2),
(9223, 9101, 9201, 8606, 9122, 's',     'S',   1),
(9224, 9101, 9201, 8606, 9122, 'm',     'M',   2);

-- ============================ 12. SKU ============================
-- spec_hash 为规范化 spec_json 的 SHA-256（键按规格编码升序）
-- 9401: {"color":"black","size":"s"}
-- 9402: {"color":"white","size":"m"}
-- 9403: 无规格 SPU 8603，spec_json={} 的哈希
INSERT INTO product_sku
(id, tenant_id, shop_id, spu_id, sku_code, sku_name, barcode, spec_json, spec_hash,
 sale_price, market_price, cost_price, currency, weight_gram, status, deleted)
VALUES
(9401, 9101, 9201, 8601, 'SKU-TEST-001', '阿尔法手机-黑S', NULL,
 '{"color":"black","size":"s"}', 'f235ea3ef705b86d6d321ad548e9f3f496c3486e0fd6194be3d82d3d7dc9d3f0',
 19900, 25900, 15000, 'TWD', NULL, 1, 0),
(9402, 9101, 9201, 8601, 'SKU-TEST-002', '阿尔法手机-白M', NULL,
 '{"color":"white","size":"m"}', '2e22ad8d4f8054d78db8cb4a3ec1599348b5d541f45dda1476091787b10cea60',
 20900, 26900, 16000, 'TWD', NULL, 1, 0),
(9403, 9101, 9201, 8603, 'SKU-TEST-003', '阿尔法无规格商品', NULL,
 '{}', '44136fa355b3678a1146ad16f7e8649e94fb4fc21fe77e8310c060f61caaff8a',
 9900, NULL, NULL, 'TWD', NULL, 1, 0),
-- 8605 的唯一 SKU：无规格、启用、价格合法，发布校验应通过
(9411, 9101, 9201, 8605, 'SKU-TEST-005', '发布完整商品默认 SKU', NULL,
 '{}', '44136fa355b3678a1146ad16f7e8649e94fb4fc21fe77e8310c060f61caaff8a',
 19900, 25900, NULL, 'TWD', NULL, 1, 0),
-- 8606（草稿）SKU 维护样本：9421/9422/9423 覆盖三种组合，白/S 组合空缺用于新增测试
-- 9421 与 9423 条码相同，用于验证同店铺条码唯一（30205）
(9421, 9101, 9201, 8606, 'SKU-TEST-006', 'SKU维护-黑S', 'BARCODE-DUP-001',
 '{"color":"black","size":"s"}', 'f235ea3ef705b86d6d321ad548e9f3f496c3486e0fd6194be3d82d3d7dc9d3f0',
 10900, 15900, 7000, 'TWD', 180, 1, 0),
(9422, 9101, 9201, 8606, 'SKU-TEST-007', 'SKU维护-白M(禁用)', NULL,
 '{"color":"white","size":"m"}', '2e22ad8d4f8054d78db8cb4a3ec1599348b5d541f45dda1476091787b10cea60',
 11900, 16900, 7500, 'TWD', 180, 0, 0),
(9423, 9101, 9201, 8606, 'SKU-TEST-008', 'SKU维护-黑M', 'BARCODE-DUP-001',
 '{"color":"black","size":"m"}', 'eb3124fc39e216dfe090e78568886e1c331c60f8dff84204c2549ec0ea4b44d2',
 9900, NULL, NULL, 'TWD', NULL, 1, 0);

-- ============================ 13. SKU 规格绑定 ============================
INSERT INTO product_sku_specification
(id, tenant_id, shop_id, spu_id, sku_id, specification_id, specification_value_id)
VALUES
(9301, 9101, 9201, 8601, 9401, 9101, 9201),  -- 9401 颜色=黑色
(9302, 9101, 9201, 8601, 9401, 9102, 9203),  -- 9401 尺码=S
(9303, 9101, 9201, 8601, 9402, 9101, 9202),  -- 9402 颜色=白色
(9304, 9101, 9201, 8601, 9402, 9102, 9204),  -- 9402 尺码=M
(9311, 9101, 9201, 8606, 9421, 9121, 9221),  -- 9421 颜色=黑色
(9312, 9101, 9201, 8606, 9421, 9122, 9223),  -- 9421 尺码=S
(9313, 9101, 9201, 8606, 9422, 9121, 9222),  -- 9422 颜色=白色
(9314, 9101, 9201, 8606, 9422, 9122, 9224),  -- 9422 尺码=M
(9315, 9101, 9201, 8606, 9423, 9121, 9221),  -- 9423 颜色=黑色
(9316, 9101, 9201, 8606, 9423, 9122, 9224);  -- 9423 尺码=M

-- ============================ 14. 商品媒体 ============================
-- URL 均带合法扩展名（严格校验开启）
-- 9501 主图、9502/9503 轮播、9504 详情图、9506 详情视频、9505 SKU 图
-- 9507 已软删（列表不可见）；9511 属于租户 9102 店铺 9204（隔离验证）
INSERT INTO product_media
(id, tenant_id, shop_id, spu_id, sku_id, media_type, media_usage, media_url, thumbnail_url, sort_no, deleted)
VALUES
(9501, 9101, 9201, 8601, NULL, 1, 1,
 'https://cdn.kemall.test/product/8601/main.jpg', NULL, 0, 0),
(9502, 9101, 9201, 8601, NULL, 1, 2,
 'https://cdn.kemall.test/product/8601/gallery-1.jpg',
 'https://cdn.kemall.test/product/8601/gallery-1-thumb.jpg', 1, 0),
(9503, 9101, 9201, 8601, NULL, 1, 2,
 'https://cdn.kemall.test/product/8601/gallery-2.png', NULL, 2, 0),
(9504, 9101, 9201, 8601, NULL, 1, 3,
 'https://cdn.kemall.test/product/8601/detail-1.jpg', NULL, 0, 0),
(9505, 9101, 9201, 8601, 9401, 1, 4,
 'https://cdn.kemall.test/product/8601/sku-9401.webp', NULL, 0, 0),
(9506, 9101, 9201, 8601, NULL, 2, 3,
 'https://cdn.kemall.test/product/8601/detail-1.mp4',
 'https://cdn.kemall.test/product/8601/detail-cover.jpg', 1, 0),
(9507, 9101, 9201, 8601, NULL, 1, 2,
 'https://cdn.kemall.test/product/8601/gallery-deleted.jpg', NULL, 3, 1),
(9511, 9102, 9204, 8602, NULL, 1, 1,
 'https://cdn.kemall.test/product/8602/main.jpg', NULL, 0, 0),
(9521, 9101, 9201, 8605, NULL, 1, 1,
 'https://cdn.kemall.test/product/8605/main.jpg', NULL, 0, 0);

-- ============================ 15. 数据自检 ============================
SELECT 'platform_category' AS tbl, COUNT(*) AS cnt FROM product_category WHERE id BETWEEN 8001 AND 8099
UNION ALL SELECT 'shop_category',    COUNT(*) FROM product_category WHERE id BETWEEN 8101 AND 8299
UNION ALL SELECT 'brand',            COUNT(*) FROM product_brand    WHERE id BETWEEN 8301 AND 8599
UNION ALL SELECT 'spu',              COUNT(*) FROM product_spu      WHERE id BETWEEN 8601 AND 8699
UNION ALL SELECT 'spu_category',     COUNT(*) FROM product_spu_category WHERE id BETWEEN 8701 AND 8799
UNION ALL SELECT 'attribute',        COUNT(*) FROM product_attribute WHERE id BETWEEN 8801 AND 8899
UNION ALL SELECT 'category_attribute', COUNT(*) FROM product_category_attribute WHERE id BETWEEN 8901 AND 8999
UNION ALL SELECT 'spu_attribute_value', COUNT(*) FROM product_spu_attribute_value WHERE id BETWEEN 9001 AND 9099
UNION ALL SELECT 'specification',     COUNT(*) FROM product_specification WHERE id BETWEEN 9101 AND 9199
UNION ALL SELECT 'specification_value', COUNT(*) FROM product_specification_value WHERE id BETWEEN 9201 AND 9299
UNION ALL SELECT 'sku',              COUNT(*) FROM product_sku WHERE id BETWEEN 9401 AND 9499
UNION ALL SELECT 'sku_specification', COUNT(*) FROM product_sku_specification WHERE id BETWEEN 9301 AND 9399
UNION ALL SELECT 'media',            COUNT(*) FROM product_media WHERE id BETWEEN 9501 AND 9599;

-- 预期树形（平台，含禁用）：
--   8001 数码
--     8002 手机 / 8003 笔记本
--   8004 服饰（status=0）
--   8005 食品
SELECT id, parent_id, category_code, category_name, level, path, status
FROM product_category
WHERE category_type = 1 AND id BETWEEN 8001 AND 8099
ORDER BY sort_no, id;
