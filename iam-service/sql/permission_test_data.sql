-- =============================================================================
-- IAM 权限中心测试数据（iam_db）
-- =============================================================================
-- 适用接口：
--   GET    /api/iam/v1/workspaces
--   GET    /api/iam/v1/workspaces/current
--   POST   /api/iam/v1/workspaces/switch
--   GET    /api/iam/v1/roles
--   GET    /api/iam/v1/roles/{roleId}
--   PATCH  /api/iam/v1/roles/{roleId}/permissions
--   GET    /api/iam/v1/permissions
--   GET    /api/iam/v1/permissions/me
--   POST   /api/iam/v1/permissions/refresh
--   PUT    /api/iam/v1/tenant-members/{memberId}/roles
--   PUT    /api/iam/v1/platform-members/{platformMemberId}/roles
--
-- 商品服务（product-service，经网关前缀 /api/product）：
--   /v1/platform/categories      平台分类 增删改查 + 树 + 排序 + 启停
--   /v1/shop/categories          商家分类 增删改查 + 树 + 排序 + 启停
--   /v1/platform/brands          平台品牌 增删改查 + 启停
--   /v1/tenant/brands            租户品牌 增删改查 + 启停
--   /v1/platform/attributes      平台属性 增删改查 + 启停
--   /v1/shop/attributes          店铺属性 增删改查 + 启停（列表含平台属性，只读）
--   /v1/shop/categories/{categoryId}/attributes  店铺分类属性模板
--   /v1/shop/spus/{spuId}/attributes             SPU 属性值 + 批量保存
--
-- 库存服务（inventory-service，经网关前缀 /api/inventory）：
--   /v1/warehouses               仓库 增删改查 + 启停
--   /v1/shop-warehouses/bindings 店铺仓库 绑定/解绑/默认/优先级 + 可用仓查询
--   /v1/stocks                   库存 初始化/入库/调整 + 单SKU/批量/按仓/按店查询
--   /v1/stock-logs               库存流水 6 维查询（复用 stock:list）
--   /v1/reservations             库存预占 预占/扣减/释放/过期 + 按订单/编号查询 + 过期积压统计
--
-- 统一密码：Test@123456
-- 统一 BCrypt：$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu
--
-- 登录示例：
--   POST /api/iam/v1/auth/login
--   {"account":"alpha_tenant_admin","accountType":"USERNAME",
--    "password":"Test@123456","clientType":"PC_WEB","deviceId":"dev-1"}
--
-- 重要：登录后会话没有工作空间，必须先调用 /workspaces/switch 选择空间，
--       再测角色/权限接口；切换会返回新的 accessToken + refreshToken。
--
-- 测试矩阵（预期结果）：
--   1. platform_admin      ├ 平台空间：GET /roles 只看得到 2 个平台角色
--                          ├ 平台空间：可分配平台角色
--                          └ 读租户角色 9511 → 40321
--   2. platform_viewer     ├ 平台空间：GET /roles 返回 2 个
--                          └ PATCH 角色权限 → 403（无 iam:role:permission:update）
--   3. platform_norole     ├ GET /workspaces 不含平台空间
--                          └ switch PLATFORM → 40314
--   4. alpha_tenant_admin  ├ switch TENANT 9101 成功
--                          ├ GET /roles 返回 9511/9512/9521/9522（层级边界修复点）
--                          ├ 读组员角色 9531（租户 B）→ 40321
--                          ├ 分配平台角色 9501 → 40321
--                          ├ 分配租户角色 9511 给 member 9402 → 成功
--                          └ 读租户角色详情 → 成功
--   5. alpha_shop_mgr      ├ switch SHOP 9101/9201 成功
--                          ├ GET /roles 只返回 9521/9522
--                          ├ 读租户角色 9511 → 40321
--                          └ PUT 租户成员角色 → 40320（必须租户空间）
--   6. alpha_shop_reader   └ GET /permissions/me 只有 iam:role:list
--   7. alpha_tenant_operator └ GET /permissions/me 有 3 个编码（无分配权限）
--   8. alpha_disabled      └ switch SHOP 9101/9202 → 40311（成员停用）
--   9. beta_tenant_admin   ├ switch TENANT 9102 成功
--                          └ switch TENANT 9101 → 40310（跨租户）
--  10. gamma_tenant_admin  └ switch TENANT 9103 → 40312（租户冻结）
--  11. alpha_shop_mgr_a3   └ switch SHOP 9101/9203 → 40313（店铺停用）
--  12. 商品服务权限（product，经网关 /api/product）：
--      platform_admin         ├ 平台分类/平台品牌 全部
--                             └ 商家分类/租户品牌 → 403（无对应权限）
--      platform_viewer        └ 平台分类/品牌只读，写操作 → 403
--      alpha_tenant_admin     ├ 商家分类 + 租户品牌 全部
--                             └ 平台分类/品牌 → 403
--      alpha_tenant_operator  └ 商家分类/租户品牌 只读
--      alpha_shop_mgr         ├ 商家分类只读
--                             └ 租户品牌 → 40320（必须租户空间）
--      alpha_shop_reader      └ 商家分类列表可读，详情 → 403
--      beta_tenant_admin      └ 商家分类 + 租户品牌 全部（数据仅限租户 9102）
--      beta_shop_mgr          └ 商家分类只读
--  13. 属性模块权限（product）：
--      platform_admin         └ 平台属性全部；店铺属性/分类属性/SPU 属性值 → 403
--      platform_viewer        └ 平台属性只读
--      alpha_tenant_admin     └ 店铺空间下：店铺属性 + 分类属性 + SPU 属性值 全部
--      alpha_shop_mgr         └ 同 alpha_tenant_admin（店铺 9101/9201）
--      alpha_shop_reader      └ 店铺属性列表 / 分类属性查询 / SPU 属性值查询
--      beta_tenant_admin      └ 店铺属性 + 分类属性 + SPU 属性值 全部（租户 9102）
--      beta_shop_mgr          └ 店铺属性 + 分类属性 + SPU 属性值 全部（店铺 9102/9204）
--  14. 规格模块权限（product，店铺空间）：
--      alpha_tenant_admin     └ 规格维度 + 规格值 + SKU 规格绑定 全部
--      alpha_shop_mgr         └ 同上（店铺 9101/9201）
--      alpha_shop_reader      └ 规格/规格值/SKU 规格 只读
--      beta_tenant_admin      └ 全部（租户 9102）
--      beta_shop_mgr          └ 全部（店铺 9102/9204）
--      platform_admin         └ 规格接口 → 403（必须在店铺空间）
--  15. 媒体模块权限（product，店铺空间）：
--      alpha_tenant_admin / alpha_shop_mgr   └ 媒体列表/详情/新增/修改/删除/排序 全部
--      alpha_shop_reader                     └ 媒体列表 + 详情
--      beta_tenant_admin / beta_shop_mgr     └ 全部（租户 9102 / 店铺 9204）
--      platform_admin                        └ 媒体接口 → 403
--  16. SPU 模块权限（product，店铺空间）：
--      alpha_tenant_admin / alpha_shop_mgr   └ SPU 增删改查 + 上下架 + 分类关联 全部
--      alpha_shop_reader                     └ SPU 列表/详情/发布校验 + 分类关联查询
--      beta_tenant_admin / beta_shop_mgr     └ 全部（租户 9102 / 店铺 9204）
--      platform_admin                        └ SPU 接口 → 403
--  17. SKU 模块权限（product，店铺空间）：
--      alpha_tenant_admin / alpha_shop_mgr   └ SKU 增删改查 + 启停 + 成本价读写
--      alpha_shop_reader                     └ SKU 列表/详情（costPrice 返回 null）
--      beta_tenant_admin / beta_shop_mgr     └ 全部（租户 9102 / 店铺 9204）
--      platform_admin                        └ SKU 接口 → 403
--  18. 库存模块权限（inventory，经网关 /api/inventory）：
--      platform_admin         └ 仓库 增删改查启停 全部；库存/预占 → 403
--      platform_viewer        └ 仓库 列表/详情
--      alpha_tenant_admin     ├ 仓库 + 绑定 + 库存 + 预占 全部（tenant + shop）
--                             └ 切换店铺空间后绑定/库存/预占 shop 范围同样可用
--      alpha_tenant_operator  └ 仓库详情/列表 + 可用仓 + 库存查询 + 预占查询（只读）
--      alpha_shop_mgr         └ 仓库 shop 全部 + 绑定全部 + 库存 shop 全部 + 预占 shop 全部
--      alpha_shop_reader      └ 仓库 shop 列表/详情 + 可用仓 + 库存 shop 查询 + 预占 shop 查询
--      beta_tenant_admin      └ 仓库 + 绑定 + 库存 + 预占 全部（租户 9102）
--      beta_shop_mgr          └ 仓库 shop + 绑定 + 库存 shop + 预占 shop 全部（店铺 9204）
-- =============================================================================

USE iam_db;

-- ============================ 0. 清理旧测试数据 ============================
-- 若曾通过注册接口创建过同名账号，一并清理，避免 uk_username 冲突
DELETE FROM user_identity
WHERE user_id IN (
    SELECT id FROM sys_user WHERE username IN (
        'platform_admin', 'platform_viewer', 'platform_norole',
        'alpha_tenant_admin', 'alpha_shop_mgr', 'alpha_shop_reader',
        'alpha_tenant_operator', 'alpha_disabled',
        'beta_tenant_admin', 'gamma_tenant_admin', 'alpha_shop_mgr_a3',
        'customer_only', 'customer_dual'
    )
);
DELETE FROM sys_user
WHERE username IN (
    'platform_admin', 'platform_viewer', 'platform_norole',
    'alpha_tenant_admin', 'alpha_shop_mgr', 'alpha_shop_reader',
    'alpha_tenant_operator', 'alpha_disabled',
    'beta_tenant_admin', 'gamma_tenant_admin', 'alpha_shop_mgr_a3',
    'customer_only', 'customer_dual'
);

DELETE FROM customer WHERE id BETWEEN 9351 AND 9399;

DELETE FROM platform_member_role WHERE id BETWEEN 9951 AND 9999;
DELETE FROM member_role WHERE id BETWEEN 9901 AND 9999;
DELETE FROM role_permission WHERE id BETWEEN 9801 AND 19999;
DELETE FROM platform_member WHERE id BETWEEN 9701 AND 9799;
DELETE FROM sys_permission WHERE id BETWEEN 9601 AND 9799;
DELETE FROM sys_role WHERE id BETWEEN 9501 AND 9599;
DELETE FROM tenant_member WHERE id BETWEEN 9401 AND 9499;
DELETE FROM user_identity WHERE user_id BETWEEN 9301 AND 9399;
DELETE FROM sys_user WHERE id BETWEEN 9301 AND 9399;
DELETE FROM shop WHERE id BETWEEN 9201 AND 9299;
DELETE FROM tenant WHERE id BETWEEN 9101 AND 9199;

-- ============================ 1. 租户 / 店铺 ============================
-- 9101 正常租户（两个可用店铺 + 一个停用店铺）
-- 9102 正常租户（用于跨租户隔离）
-- 9103 冻结租户（用于 40312）
INSERT INTO tenant (id, tenant_code, tenant_name, plan_code, status, expires_at) VALUES
(9101, 't-alpha', '阿尔法科技', 'PRO', 1, '2029-12-31 23:59:59.000'),
(9102, 't-beta',  '贝塔科技',   'BASIC', 1, '2029-12-31 23:59:59.000'),
(9103, 't-gamma', '伽马科技',   'BASIC', 2, '2029-12-31 23:59:59.000');

INSERT INTO shop (id, tenant_id, shop_code, shop_name, status) VALUES
(9201, 9101, 'shop-a1', '阿尔法旗舰店', 1),
(9202, 9101, 'shop-a2', '阿尔法二店',   1),
(9203, 9101, 'shop-a3', '阿尔法停用店', 2),
(9204, 9102, 'shop-b1', '贝塔店',       1);

-- ============================ 2. 账号 ============================
-- 密码统一 Test@123456（BCrypt, strength=10）
INSERT INTO sys_user (id, username, password_hash, nickname, status) VALUES
(9301, 'platform_admin',       '$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu', '平台超管',     1),
(9302, 'platform_viewer',      '$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu', '平台只读',     1),
(9303, 'platform_norole',      '$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu', '平台无角色',   1),
(9304, 'alpha_tenant_admin',   '$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu', '阿尔法租户管理员', 1),
(9305, 'alpha_shop_mgr',       '$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu', '阿尔法店铺管理员', 1),
(9306, 'alpha_shop_reader',    '$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu', '阿尔法店铺只读',   1),
(9307, 'alpha_tenant_operator','$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu', '阿尔法租户运营',   1),
(9308, 'alpha_disabled',       '$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu', '阿尔法停用成员',   1),
(9309, 'beta_tenant_admin',    '$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu', '贝塔租户管理员',   1),
(9310, 'gamma_tenant_admin',   '$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu', '伽马租户管理员',   1),
(9311, 'alpha_shop_mgr_a3',    '$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu', '停用店铺管理员',   1),
(9312, 'customer_only',        '$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu', '纯消费者',       1),
(9313, 'customer_dual',        '$2a$10$ep3Wl2n0osDyac9JhKx.AOhFQPUzugh9MPM9Y8gdJw22UGiDgVbHu', '消费者兼租户成员', 1);

-- ============================ 3. 租户 / 店铺成员 ============================
-- shop_id = 0 表示租户级成员；停用成员 status = 2
INSERT INTO tenant_member (id, tenant_id, shop_id, user_id, member_type, status) VALUES
(9401, 9101, 0,    9304, 3, 1),  -- alpha_tenant_admin：租户管理员
(9402, 9101, 9201, 9305, 2, 1),  -- alpha_shop_mgr：店铺 A1 员工
(9403, 9101, 9201, 9306, 2, 1),  -- alpha_shop_reader：店铺 A1 只读
(9404, 9101, 0,    9307, 2, 1),  -- alpha_tenant_operator：租户级运营
(9405, 9101, 9202, 9308, 2, 2),  -- alpha_disabled：店铺 A2 已停用
(9406, 9102, 0,    9309, 3, 1),  -- beta_tenant_admin
(9407, 9103, 0,    9310, 3, 1),  -- gamma_tenant_admin（租户本身冻结）
(9408, 9101, 9203, 9311, 2, 1),  -- alpha_shop_mgr_a3（店铺本身停用）
(9409, 9101, 0,    9313, 2, 1);  -- customer_dual：兼具租户成员身份

-- ============================ 4. 平台成员 ============================
-- 消费者身份
INSERT INTO customer (id, user_id, status) VALUES
(9351, 9312, 1),  -- customer_only：纯消费者，登录后 workspaceRequired=false
(9352, 9313, 1);  -- customer_dual：消费者 + 租户成员，workspaceRequired=true

INSERT INTO platform_member (id, user_id, status) VALUES
(9701, 9301, 1),  -- platform_admin：有合规平台角色
(9702, 9302, 1),  -- platform_viewer：有平台只读角色
(9703, 9303, 1);  -- platform_norole：无平台角色 → 40314

-- ============================ 5. 角色 ============================
-- scope_type：0 平台 / 1 租户 / 2 店铺；平台角色 tenant_id = 0
INSERT INTO sys_role (id, tenant_id, role_code, role_name, scope_type, status) VALUES
-- 平台
(9501, 0,    'platform_super_admin', '平台超级管理员', 0, 1),
(9502, 0,    'platform_viewer',      '平台只读',       0, 1),
-- 租户 9101
(9511, 9101, 't_tenant_admin',       '租户管理员',     1, 1),
(9512, 9101, 't_tenant_operator',    '租户运营',       1, 1),
(9521, 9101, 't_shop_manager',       '店铺管理员',     2, 1),
(9522, 9101, 't_shop_viewer',        '店铺只读',       2, 1),
-- 租户 9102
(9531, 9102, 'b_tenant_admin',       '贝塔租户管理员', 1, 1),
(9541, 9102, 'b_shop_manager',       '贝塔店铺管理员', 2, 1),
-- 租户 9103（冻结）
(9551, 9103, 'g_tenant_admin',       '伽马租户管理员', 1, 1);

-- ============================ 6. 权限字典 ============================
INSERT INTO sys_permission (id, perm_code, perm_name, perm_type) VALUES
(9601, 'iam:role:list',              '角色列表',     1),
(9602, 'iam:role:read',              '角色详情',     1),
(9603, 'iam:role:permission:update', '角色权限维护', 1),
(9604, 'iam:permission:list',        '权限字典查询', 1),
(9605, 'iam:member:role:assign',     '租户成员角色分配', 1),
(9606, 'iam:platform:role:assign',   '平台成员角色分配', 1),
-- 租户与店铺管理（tenancy）
(9607, 'iam:tenant:list',            '租户列表',     1),
(9608, 'iam:tenant:read',            '租户详情',     1),
(9609, 'iam:tenant:create',          '创建租户',     1),
(9610, 'iam:tenant:status',          '租户状态管理', 1),
(9611, 'iam:shop:list',              '店铺列表',     1),
(9612, 'iam:shop:read',              '店铺详情',     1),
(9613, 'iam:shop:create',            '创建店铺',     1),
(9614, 'iam:shop:status',            '店铺状态管理', 1),
(9615, 'iam:member:list',            '成员列表',     1),
(9616, 'iam:member:add',             '成员加入',     1),
(9617, 'iam:member:status',          '成员禁用启用', 1),
(9618, 'iam:member:remove',          '成员移除',     1),
-- 平台管理员管理（platform）
(9619, 'iam:platform:member:list',   '平台成员列表',   1),
(9620, 'iam:platform:member:read',   '平台成员详情',   1),
(9621, 'iam:platform:member:create', '创建平台成员',   1),
(9622, 'iam:platform:member:status', '平台成员禁用启用', 1),
-- 商品-平台分类管理（product）
(9630, 'product:platform:category:list',   '平台分类列表',   1),
(9631, 'product:platform:category:read',   '平台分类详情',   1),
(9632, 'product:platform:category:create', '新增平台分类',   1),
(9633, 'product:platform:category:update', '修改平台分类',   1),
(9634, 'product:platform:category:delete', '删除平台分类',   1),
(9635, 'product:platform:category:status', '平台分类启停',   1),
(9636, 'product:platform:category:sort',   '平台分类排序',   1),
-- 商品-商家分类管理（product）
(9637, 'product:shop:category:list',   '商家分类列表',   1),
(9638, 'product:shop:category:read',   '商家分类详情',   1),
(9639, 'product:shop:category:create', '新增商家分类',   1),
(9640, 'product:shop:category:update', '修改商家分类',   1),
(9641, 'product:shop:category:delete', '删除商家分类',   1),
(9642, 'product:shop:category:status', '商家分类启停',   1),
(9643, 'product:shop:category:sort',   '商家分类排序',   1),
-- 商品-平台品牌管理（product）
(9644, 'product:platform:brand:list',   '平台品牌列表',   1),
(9645, 'product:platform:brand:read',   '平台品牌详情',   1),
(9646, 'product:platform:brand:create', '新增平台品牌',   1),
(9647, 'product:platform:brand:update', '修改平台品牌',   1),
(9648, 'product:platform:brand:delete', '删除平台品牌',   1),
(9649, 'product:platform:brand:status', '平台品牌启停',   1),
-- 商品-租户品牌管理（product）
(9650, 'product:tenant:brand:list',   '租户品牌列表',   1),
(9651, 'product:tenant:brand:read',   '租户品牌详情',   1),
(9652, 'product:tenant:brand:create', '新增租户品牌',   1),
(9653, 'product:tenant:brand:update', '修改租户品牌',   1),
(9654, 'product:tenant:brand:delete', '删除租户品牌',   1),
(9655, 'product:tenant:brand:status', '租户品牌启停',   1),
-- 商品-平台属性定义（product）
(9656, 'product:platform:attribute:list',   '平台属性列表',   1),
(9657, 'product:platform:attribute:read',   '平台属性详情',   1),
(9658, 'product:platform:attribute:create', '新增平台属性',   1),
(9659, 'product:platform:attribute:update', '修改平台属性',   1),
(9660, 'product:platform:attribute:delete', '删除平台属性',   1),
(9661, 'product:platform:attribute:status', '平台属性启停',   1),
-- 商品-店铺属性定义（product）
(9662, 'product:shop:attribute:list',   '店铺属性列表',   1),
(9663, 'product:shop:attribute:read',   '店铺属性详情',   1),
(9664, 'product:shop:attribute:create', '新增店铺属性',   1),
(9665, 'product:shop:attribute:update', '修改店铺属性',   1),
(9666, 'product:shop:attribute:delete', '删除店铺属性',   1),
(9667, 'product:shop:attribute:status', '店铺属性启停',   1),
-- 商品-店铺分类属性模板（product）
(9668, 'product:shop:category-attribute:list',   '店铺分类属性查询', 1),
(9669, 'product:shop:category-attribute:create', '店铺分类关联属性', 1),
(9670, 'product:shop:category-attribute:delete', '店铺分类移除属性', 1),
(9671, 'product:shop:category-attribute:sort',   '店铺分类属性排序', 1),
-- 商品-SPU 属性值（product）
(9672, 'product:shop:spu:attribute:list',   'SPU 属性值查询', 1),
(9673, 'product:shop:spu:attribute:create', 'SPU 属性值新增', 1),
(9674, 'product:shop:spu:attribute:update', 'SPU 属性值修改', 1),
(9675, 'product:shop:spu:attribute:delete', 'SPU 属性值删除', 1),
(9676, 'product:shop:spu:attribute:batch',  'SPU 属性值批量保存', 1),
-- 商品-SPU 规格维度（product）
(9677, 'product:shop:spu:specification:list',   '规格维度列表', 1),
(9678, 'product:shop:spu:specification:read',   '规格维度详情', 1),
(9679, 'product:shop:spu:specification:create', '新增规格维度', 1),
(9680, 'product:shop:spu:specification:update', '修改规格维度', 1),
(9681, 'product:shop:spu:specification:delete', '删除规格维度', 1),
(9682, 'product:shop:spu:specification:sort',   '规格维度排序', 1),
-- 商品-SPU 规格值（product）
(9683, 'product:shop:spu:spec-value:list',   '规格值列表', 1),
(9684, 'product:shop:spu:spec-value:create', '新增规格值', 1),
(9685, 'product:shop:spu:spec-value:update', '修改规格值', 1),
(9686, 'product:shop:spu:spec-value:delete', '删除规格值', 1),
(9687, 'product:shop:spu:spec-value:sort',   '规格值排序', 1),
-- 商品-SKU 规格绑定（product）
(9688, 'product:shop:spu:sku-spec:list', 'SKU 规格查询', 1),
(9689, 'product:shop:spu:sku-spec:bind', 'SKU 规格绑定', 1),
-- 商品-SPU 媒体（product）
(9690, 'product:shop:spu:media:list',   '商品媒体列表', 1),
(9691, 'product:shop:spu:media:read',   '商品媒体详情', 1),
(9692, 'product:shop:spu:media:create', '新增商品媒体', 1),
(9693, 'product:shop:spu:media:update', '修改商品媒体', 1),
(9694, 'product:shop:spu:media:delete', '删除商品媒体', 1),
(9695, 'product:shop:spu:media:sort',   '商品媒体排序', 1),
-- 商品-SPU 主体（product）
(9696, 'product:shop:spu:list',      'SPU 列表', 1),
(9697, 'product:shop:spu:read',      'SPU 详情与发布校验', 1),
(9698, 'product:shop:spu:create',    '新增 SPU', 1),
(9699, 'product:shop:spu:update',    '修改 SPU', 1),
(9700, 'product:shop:spu:delete',    '删除 SPU', 1),
(9701, 'product:shop:spu:on-shelf',  '商品上架', 1),
(9702, 'product:shop:spu:off-shelf', '商品下架', 1),
-- 商品-SPU 分类关联（product）
(9703, 'product:shop:spu:category:list',   'SPU 分类关联查询', 1),
(9704, 'product:shop:spu:category:save',   'SPU 分类关联批量保存', 1),
(9705, 'product:shop:spu:category:remove', '移除 SPU 分类关联', 1),
(9706, 'product:shop:spu:category:sort',   'SPU 分类关联排序', 1),
-- 商品-SKU（product）
(9707, 'product:shop:spu:sku:list',    'SKU 列表', 1),
(9708, 'product:shop:spu:sku:read',    'SKU 详情', 1),
(9709, 'product:shop:spu:sku:create',  '新增 SKU', 1),
(9710, 'product:shop:spu:sku:update',  '修改 SKU', 1),
(9711, 'product:shop:spu:sku:delete',  '删除 SKU', 1),
(9712, 'product:shop:spu:sku:status',  'SKU 启停', 1),
(9713, 'product:shop:spu:sku:cost:read',   '查看 SKU 成本价', 1),
(9714, 'product:shop:spu:sku:cost:update', '维护 SKU 成本价', 1),
-- 商品-平台 SPU 查询（product）
(9715, 'product:platform:spu:list', '平台商品列表', 1),
(9716, 'product:platform:spu:read', '平台商品详情', 1),
-- ===== 库存服务（inventory）=====
-- 仓库管理（warehouse）：tenant / shop 双范围
(9717, 'inventory:tenant:warehouse:create',  '新增仓库',     1),
(9718, 'inventory:shop:warehouse:create',    '新增仓库',     1),
(9719, 'inventory:tenant:warehouse:update',  '修改仓库',     1),
(9720, 'inventory:shop:warehouse:update',    '修改仓库',     1),
(9721, 'inventory:tenant:warehouse:status',  '仓库启停',     1),
(9722, 'inventory:shop:warehouse:status',    '仓库启停',     1),
(9723, 'inventory:tenant:warehouse:read',    '仓库详情',     1),
(9724, 'inventory:shop:warehouse:read',      '仓库详情',     1),
(9725, 'inventory:tenant:warehouse:list',    '仓库列表',     1),
(9726, 'inventory:shop:warehouse:list',      '仓库列表',     1),
-- 店铺仓库绑定（binding）：仅店铺范围
(9727, 'inventory:shop:binding:bind',        '绑定仓库',     1),
(9728, 'inventory:shop:binding:unbind',      '解绑仓库',     1),
(9729, 'inventory:shop:binding:default',     '设置默认仓',   1),
(9730, 'inventory:shop:binding:priority',    '调整绑定优先级', 1),
(9731, 'inventory:shop:binding:list',        '可用仓库查询', 1),
-- 库存数量（stock）：tenant / shop 双范围（流水查询复用 stock:list）
(9732, 'inventory:tenant:stock:initialize',  '库存初始化',   1),
(9733, 'inventory:shop:stock:initialize',    '库存初始化',   1),
(9734, 'inventory:tenant:stock:inbound',     '库存入库',     1),
(9735, 'inventory:shop:stock:inbound',       '库存入库',     1),
(9736, 'inventory:tenant:stock:adjust',      '库存调整',     1),
(9737, 'inventory:shop:stock:adjust',        '库存调整',     1),
(9738, 'inventory:tenant:stock:list',        '库存查询',     1),
(9739, 'inventory:shop:stock:list',          '库存查询',     1),
-- 库存预占（reservation）：tenant / shop 双范围（预占须店铺发起，shop 范围实际生效）
(9740, 'inventory:tenant:reservation:reserve',  '创建预占',   1),
(9741, 'inventory:shop:reservation:reserve',    '创建预占',   1),
(9742, 'inventory:tenant:reservation:deduct',   '预占扣减',   1),
(9743, 'inventory:shop:reservation:deduct',     '预占扣减',   1),
(9744, 'inventory:tenant:reservation:release',  '预占释放',   1),
(9745, 'inventory:shop:reservation:release',    '预占释放',   1),
(9746, 'inventory:tenant:reservation:expire',   '预占过期',   1),
(9747, 'inventory:shop:reservation:expire',     '预占过期',   1),
(9748, 'inventory:tenant:reservation:list',     '预占查询',   1),
(9749, 'inventory:shop:reservation:list',       '预占查询',   1),
-- ===== 营销服务（marketing）=====
-- 活动：tenant / shop 双范围
(9750, 'marketing:tenant:activity:create',      '新增活动',   1),
(9751, 'marketing:shop:activity:create',        '新增活动',   1),
(9752, 'marketing:tenant:activity:update',      '编辑活动与规则', 1),
(9753, 'marketing:shop:activity:update',        '编辑活动与规则', 1),
(9754, 'marketing:tenant:activity:query',       '活动查询',   1),
(9755, 'marketing:shop:activity:query',         '活动查询',   1),
(9756, 'marketing:tenant:activity:publish',     '活动发布与状态变更', 1),
(9757, 'marketing:shop:activity:publish',       '活动发布与状态变更', 1),
-- 优惠券模板：tenant / shop 双范围
(9758, 'marketing:tenant:coupon:create',        '新增优惠券模板', 1),
(9759, 'marketing:shop:coupon:create',          '新增优惠券模板', 1),
(9760, 'marketing:tenant:coupon:update',        '编辑优惠券模板', 1),
(9761, 'marketing:shop:coupon:update',          '编辑优惠券模板', 1),
(9762, 'marketing:tenant:coupon:publish',       '优惠券上架下架', 1),
(9763, 'marketing:shop:coupon:publish',         '优惠券上架下架', 1),
(9764, 'marketing:tenant:coupon:query',         '优惠券模板查询', 1),
(9765, 'marketing:shop:coupon:query',           '优惠券模板查询', 1),
-- 用户券实例：撤销
(9766, 'marketing:tenant:coupon:revoke',        '撤销用户优惠券', 1),
(9767, 'marketing:shop:coupon:revoke',          '撤销用户优惠券', 1);

-- ============================ 7. 角色-权限 ============================
INSERT INTO role_permission (id, role_id, permission_id) VALUES
-- 平台超管：全部
(9801, 9501, 9601),
(9802, 9501, 9602),
(9803, 9501, 9603),
(9804, 9501, 9604),
(9805, 9501, 9605),
(9806, 9501, 9606),
-- 平台只读
(9807, 9502, 9601),
(9808, 9502, 9602),
(9809, 9502, 9604),
-- 阿尔法租户管理员
(9810, 9511, 9601),
(9811, 9511, 9602),
(9812, 9511, 9603),
(9813, 9511, 9604),
(9814, 9511, 9605),
-- 阿尔法租户运营
(9815, 9512, 9601),
(9816, 9512, 9602),
(9817, 9512, 9604),
-- 阿尔法店铺管理员
(9818, 9521, 9601),
(9819, 9521, 9602),
(9820, 9521, 9604),
-- 阿尔法店铺只读
(9821, 9522, 9601),
-- 贝塔租户管理员
(9822, 9531, 9601),
(9823, 9531, 9602),
(9824, 9531, 9604),
(9825, 9531, 9605),
-- 贝塔店铺管理员
(9826, 9541, 9601),
(9827, 9541, 9602),
-- 伽马租户管理员
(9828, 9551, 9601),
-- ===== 租户与店铺管理权限 =====
-- 平台超管：tenancy 全部
(9830, 9501, 9607),
(9831, 9501, 9608),
(9832, 9501, 9609),
(9833, 9501, 9610),
(9834, 9501, 9611),
(9835, 9501, 9612),
(9836, 9501, 9613),
(9837, 9501, 9614),
(9838, 9501, 9615),
(9839, 9501, 9616),
(9840, 9501, 9617),
(9841, 9501, 9618),
-- 平台只读
(9842, 9502, 9607),
(9843, 9502, 9608),
(9844, 9502, 9611),
(9845, 9502, 9612),
(9846, 9502, 9615),
-- 阿尔法租户管理员：本租户店铺 + 成员全部
(9847, 9511, 9608),
(9848, 9511, 9611),
(9849, 9511, 9612),
(9850, 9511, 9613),
(9851, 9511, 9614),
(9852, 9511, 9615),
(9853, 9511, 9616),
(9854, 9511, 9617),
(9855, 9511, 9618),
-- 阿尔法租户运营：只读
(9856, 9512, 9608),
(9857, 9512, 9611),
(9858, 9512, 9612),
(9859, 9512, 9615),
-- 阿尔法店铺管理员
(9860, 9521, 9612),
(9861, 9521, 9615),
-- 阿尔法店铺只读
(9862, 9522, 9612),
-- 贝塔租户管理员
(9863, 9531, 9608),
(9864, 9531, 9611),
(9865, 9531, 9612),
(9866, 9531, 9613),
(9867, 9531, 9614),
(9868, 9531, 9615),
(9869, 9531, 9616),
(9870, 9531, 9617),
(9871, 9531, 9618),
-- 贝塔店铺管理员
(9872, 9541, 9612),
(9873, 9541, 9615),
-- 伽马租户管理员
(9874, 9551, 9608),
-- ===== 平台管理员管理权限 =====
(9875, 9501, 9619),
(9876, 9501, 9620),
(9877, 9501, 9621),
(9878, 9501, 9622),
(9879, 9502, 9619),
(9880, 9502, 9620),
-- ===== 商品服务权限 =====
-- 平台超管：平台分类 + 平台品牌全部
(9890, 9501, 9630),
(9891, 9501, 9631),
(9892, 9501, 9632),
(9893, 9501, 9633),
(9894, 9501, 9634),
(9895, 9501, 9635),
(9896, 9501, 9636),
(9897, 9501, 9644),
(9898, 9501, 9645),
(9899, 9501, 9646),
(9900, 9501, 9647),
(9901, 9501, 9648),
(9902, 9501, 9649),
-- 平台只读：平台分类/品牌只读
(9903, 9502, 9630),
(9904, 9502, 9631),
(9905, 9502, 9644),
(9906, 9502, 9645),
-- 阿尔法租户管理员：商家分类 + 租户品牌全部
(9907, 9511, 9637),
(9908, 9511, 9638),
(9909, 9511, 9639),
(9910, 9511, 9640),
(9911, 9511, 9641),
(9912, 9511, 9642),
(9913, 9511, 9643),
(9914, 9511, 9650),
(9915, 9511, 9651),
(9916, 9511, 9652),
(9917, 9511, 9653),
(9918, 9511, 9654),
(9919, 9511, 9655),
-- 阿尔法租户运营：商家分类/租户品牌只读
(9920, 9512, 9637),
(9921, 9512, 9638),
(9922, 9512, 9650),
(9923, 9512, 9651),
-- 阿尔法店铺管理员：商家分类只读
(9924, 9521, 9637),
(9925, 9521, 9638),
-- 阿尔法店铺只读：商家分类列表
(9926, 9522, 9637),
-- 贝塔租户管理员：商家分类 + 租户品牌全部
(9927, 9531, 9637),
(9928, 9531, 9638),
(9929, 9531, 9639),
(9930, 9531, 9640),
(9931, 9531, 9641),
(9932, 9531, 9642),
(9933, 9531, 9643),
(9934, 9531, 9650),
(9935, 9531, 9651),
(9936, 9531, 9652),
(9937, 9531, 9653),
(9938, 9531, 9654),
(9939, 9531, 9655),
-- 贝塔店铺管理员：商家分类只读
(9940, 9541, 9637),
(9941, 9541, 9638),
-- ===== 属性模块权限 =====
-- 平台超管：平台属性全部
(9942, 9501, 9656),
(9943, 9501, 9657),
(9944, 9501, 9658),
(9945, 9501, 9659),
(9946, 9501, 9660),
(9947, 9501, 9661),
-- 平台只读：平台属性只读
(9948, 9502, 9656),
(9949, 9502, 9657),
-- 阿尔法租户管理员：店铺属性 + 分类属性 + SPU 属性值 全部
(9950, 9511, 9662), (9951, 9511, 9663), (9952, 9511, 9664), (9953, 9511, 9665),
(9954, 9511, 9666), (9955, 9511, 9667), (9956, 9511, 9668), (9957, 9511, 9669),
(9958, 9511, 9670), (9959, 9511, 9671), (9960, 9511, 9672), (9961, 9511, 9673),
(9962, 9511, 9674), (9963, 9511, 9675), (9964, 9511, 9676),
-- 阿尔法店铺管理员：店铺属性 + 分类属性 + SPU 属性值 全部
(9965, 9521, 9662), (9966, 9521, 9663), (9967, 9521, 9664), (9968, 9521, 9665),
(9969, 9521, 9666), (9970, 9521, 9667), (9971, 9521, 9668), (9972, 9521, 9669),
(9973, 9521, 9670), (9974, 9521, 9671), (9975, 9521, 9672), (9976, 9521, 9673),
(9977, 9521, 9674), (9978, 9521, 9675), (9979, 9521, 9676),
-- 阿尔法店铺只读：列表/查询类
(9980, 9522, 9662),
(9981, 9522, 9668),
(9982, 9522, 9672),
-- 贝塔租户管理员：店铺属性 + 分类属性 + SPU 属性值 全部
(9983, 9531, 9662), (9984, 9531, 9663), (9985, 9531, 9664), (9986, 9531, 9665),
(9987, 9531, 9666), (9988, 9531, 9667), (9989, 9531, 9668), (9990, 9531, 9669),
(9991, 9531, 9670), (9992, 9531, 9671), (9993, 9531, 9672), (9994, 9531, 9673),
(9995, 9531, 9674), (9996, 9531, 9675), (9997, 9531, 9676),
-- 贝塔店铺管理员：店铺属性 + 分类属性 + SPU 属性值 全部
(9998, 9541, 9662), (9999, 9541, 9663), (10000, 9541, 9664), (10001, 9541, 9665),
(10002, 9541, 9666), (10003, 9541, 9667), (10004, 9541, 9668), (10005, 9541, 9669),
(10006, 9541, 9670), (10007, 9541, 9671), (10008, 9541, 9672), (10009, 9541, 9673),
(10010, 9541, 9674), (10011, 9541, 9675), (10012, 9541, 9676),
-- ===== 规格模块权限 =====
-- 阿尔法租户管理员：规格维度 + 规格值 + SKU 规格绑定 全部
(10013, 9511, 9677), (10014, 9511, 9678), (10015, 9511, 9679), (10016, 9511, 9680),
(10017, 9511, 9681), (10018, 9511, 9682), (10019, 9511, 9683), (10020, 9511, 9684),
(10021, 9511, 9685), (10022, 9511, 9686), (10023, 9511, 9687), (10024, 9511, 9688),
(10025, 9511, 9689),
-- 阿尔法店铺管理员：全部
(10026, 9521, 9677), (10027, 9521, 9678), (10028, 9521, 9679), (10029, 9521, 9680),
(10030, 9521, 9681), (10031, 9521, 9682), (10032, 9521, 9683), (10033, 9521, 9684),
(10034, 9521, 9685), (10035, 9521, 9686), (10036, 9521, 9687), (10037, 9521, 9688),
(10038, 9521, 9689),
-- 阿尔法店铺只读：规格/规格值/SKU 规格查询
(10039, 9522, 9677), (10040, 9522, 9678), (10041, 9522, 9683), (10042, 9522, 9688),
-- 贝塔租户管理员：全部
(10043, 9531, 9677), (10044, 9531, 9678), (10045, 9531, 9679), (10046, 9531, 9680),
(10047, 9531, 9681), (10048, 9531, 9682), (10049, 9531, 9683), (10050, 9531, 9684),
(10051, 9531, 9685), (10052, 9531, 9686), (10053, 9531, 9687), (10054, 9531, 9688),
(10055, 9531, 9689),
-- 贝塔店铺管理员：全部
(10056, 9541, 9677), (10057, 9541, 9678), (10058, 9541, 9679), (10059, 9541, 9680),
(10060, 9541, 9681), (10061, 9541, 9682), (10062, 9541, 9683), (10063, 9541, 9684),
(10064, 9541, 9685), (10065, 9541, 9686), (10066, 9541, 9687), (10067, 9541, 9688),
(10068, 9541, 9689),
-- ===== 媒体模块权限 =====
-- 阿尔法租户管理员 / 阿尔法店铺管理员：媒体全部
(10069, 9511, 9690), (10070, 9511, 9691), (10071, 9511, 9692),
(10072, 9511, 9693), (10073, 9511, 9694), (10074, 9511, 9695),
(10075, 9521, 9690), (10076, 9521, 9691), (10077, 9521, 9692),
(10078, 9521, 9693), (10079, 9521, 9694), (10080, 9521, 9695),
-- 阿尔法店铺只读：列表 + 详情
(10081, 9522, 9690), (10082, 9522, 9691),
-- 贝塔租户管理员 / 贝塔店铺管理员：媒体全部
(10083, 9531, 9690), (10084, 9531, 9691), (10085, 9531, 9692),
(10086, 9531, 9693), (10087, 9531, 9694), (10088, 9531, 9695),
(10089, 9541, 9690), (10090, 9541, 9691), (10091, 9541, 9692),
(10092, 9541, 9693), (10093, 9541, 9694), (10094, 9541, 9695),
-- ===== SPU 主体与分类关联权限 =====
-- 阿尔法租户管理员 / 阿尔法店铺管理员：SPU 全部 + 分类关联全部
(10095, 9511, 9696), (10096, 9511, 9697), (10097, 9511, 9698), (10098, 9511, 9699),
(10099, 9511, 9700), (10100, 9511, 9701), (10101, 9511, 9702), (10102, 9511, 9703),
(10103, 9511, 9704), (10104, 9511, 9705), (10105, 9511, 9706),
(10106, 9521, 9696), (10107, 9521, 9697), (10108, 9521, 9698), (10109, 9521, 9699),
(10110, 9521, 9700), (10111, 9521, 9701), (10112, 9521, 9702), (10113, 9521, 9703),
(10114, 9521, 9704), (10115, 9521, 9705), (10116, 9521, 9706),
-- 阿尔法店铺只读：列表 + 详情 + 分类关联查询
(10117, 9522, 9696), (10118, 9522, 9697), (10119, 9522, 9703),
-- 贝塔租户管理员 / 贝塔店铺管理员：全部
(10120, 9531, 9696), (10121, 9531, 9697), (10122, 9531, 9698), (10123, 9531, 9699),
(10124, 9531, 9700), (10125, 9531, 9701), (10126, 9531, 9702), (10127, 9531, 9703),
(10128, 9531, 9704), (10129, 9531, 9705), (10130, 9531, 9706),
(10131, 9541, 9696), (10132, 9541, 9697), (10133, 9541, 9698), (10134, 9541, 9699),
(10135, 9541, 9700), (10136, 9541, 9701), (10137, 9541, 9702), (10138, 9541, 9703),
(10139, 9541, 9704), (10140, 9541, 9705), (10141, 9541, 9706),
-- ===== SKU 权限（含成本价读写） =====
-- 阿尔法租户管理员 / 阿尔法店铺管理员：SKU 全部 + 成本价读写
(10142, 9511, 9707), (10143, 9511, 9708), (10144, 9511, 9709), (10145, 9511, 9710),
(10146, 9511, 9711), (10147, 9511, 9712), (10148, 9511, 9713), (10149, 9511, 9714),
(10150, 9521, 9707), (10151, 9521, 9708), (10152, 9521, 9709), (10153, 9521, 9710),
(10154, 9521, 9711), (10155, 9521, 9712), (10156, 9521, 9713), (10157, 9521, 9714),
-- 阿尔法店铺只读：列表 + 详情（无成本价权限）
(10158, 9522, 9707), (10159, 9522, 9708),
-- 贝塔租户管理员 / 贝塔店铺管理员：全部 + 成本价
(10160, 9531, 9707), (10161, 9531, 9708), (10162, 9531, 9709), (10163, 9531, 9710),
(10164, 9531, 9711), (10165, 9531, 9712), (10166, 9531, 9713), (10167, 9531, 9714),
(10168, 9541, 9707), (10169, 9541, 9708), (10170, 9541, 9709), (10171, 9541, 9710),
(10172, 9541, 9711), (10173, 9541, 9712), (10174, 9541, 9713), (10175, 9541, 9714),
-- ===== 平台商品查询权限 =====
-- 平台超管：平台商品列表 + 详情
(10176, 9501, 9715), (10177, 9501, 9716),
-- 平台只读：平台商品列表 + 详情
(10178, 9502, 9715), (10179, 9502, 9716),
-- ===== 库存服务权限（inventory）=====
-- 平台超管：仓库管理（tenant + shop）全部；库存/预占为租户/店铺业务，平台不直接操作
(10180, 9501, 9717), (10181, 9501, 9718), (10182, 9501, 9719), (10183, 9501, 9720),
(10184, 9501, 9721), (10185, 9501, 9722), (10186, 9501, 9723), (10187, 9501, 9724),
(10188, 9501, 9725), (10189, 9501, 9726),
-- 平台只读：仓库列表 + 详情
(10190, 9502, 9723), (10191, 9502, 9724), (10192, 9502, 9725), (10193, 9502, 9726),
-- 阿尔法租户管理员：仓库 + 绑定 + 库存 + 预占（tenant + shop）全部
(10194, 9511, 9717), (10195, 9511, 9718), (10196, 9511, 9719), (10197, 9511, 9720),
(10198, 9511, 9721), (10199, 9511, 9722), (10200, 9511, 9723), (10201, 9511, 9724),
(10202, 9511, 9725), (10203, 9511, 9726),
(10204, 9511, 9727), (10205, 9511, 9728), (10206, 9511, 9729), (10207, 9511, 9730), (10208, 9511, 9731),
(10209, 9511, 9732), (10210, 9511, 9733), (10211, 9511, 9734), (10212, 9511, 9735),
(10213, 9511, 9736), (10214, 9511, 9737), (10215, 9511, 9738), (10216, 9511, 9739),
(10217, 9511, 9740), (10218, 9511, 9741), (10219, 9511, 9742), (10220, 9511, 9743),
(10221, 9511, 9744), (10222, 9511, 9745), (10223, 9511, 9746), (10224, 9511, 9747),
(10225, 9511, 9748), (10226, 9511, 9749),
-- 阿尔法租户运营：只读（仓库详情/列表 + 可用仓库 + 库存查询 + 预占查询）
(10227, 9512, 9723), (10228, 9512, 9724), (10229, 9512, 9725), (10230, 9512, 9726),
(10231, 9512, 9731),
(10232, 9512, 9738), (10233, 9512, 9739),
(10234, 9512, 9748), (10235, 9512, 9749),
-- 阿尔法店铺管理员：仓库 shop 全部 + 绑定全部 + 库存 shop 全部 + 预占 shop 全部
(10236, 9521, 9718), (10237, 9521, 9720), (10238, 9521, 9722), (10239, 9521, 9724), (10240, 9521, 9726),
(10241, 9521, 9727), (10242, 9521, 9728), (10243, 9521, 9729), (10244, 9521, 9730), (10245, 9521, 9731),
(10246, 9521, 9733), (10247, 9521, 9735), (10248, 9521, 9737), (10249, 9521, 9739),
(10250, 9521, 9741), (10251, 9521, 9743), (10252, 9521, 9745), (10253, 9521, 9747), (10254, 9521, 9749),
-- 阿尔法店铺只读：shop 范围只读
(10255, 9522, 9724), (10256, 9522, 9726),
(10257, 9522, 9731),
(10258, 9522, 9739),
(10259, 9522, 9749),
-- 贝塔租户管理员：同阿尔法租户管理员
(10260, 9531, 9717), (10261, 9531, 9718), (10262, 9531, 9719), (10263, 9531, 9720),
(10264, 9531, 9721), (10265, 9531, 9722), (10266, 9531, 9723), (10267, 9531, 9724),
(10268, 9531, 9725), (10269, 9531, 9726),
(10270, 9531, 9727), (10271, 9531, 9728), (10272, 9531, 9729), (10273, 9531, 9730), (10274, 9531, 9731),
(10275, 9531, 9732), (10276, 9531, 9733), (10277, 9531, 9734), (10278, 9531, 9735),
(10279, 9531, 9736), (10280, 9531, 9737), (10281, 9531, 9738), (10282, 9531, 9739),
(10283, 9531, 9740), (10284, 9531, 9741), (10285, 9531, 9742), (10286, 9531, 9743),
(10287, 9531, 9744), (10288, 9531, 9745), (10289, 9531, 9746), (10290, 9531, 9747),
(10291, 9531, 9748), (10292, 9531, 9749),
-- 贝塔店铺管理员：同阿尔法店铺管理员
(10293, 9541, 9718), (10294, 9541, 9720), (10295, 9541, 9722), (10296, 9541, 9724), (10297, 9541, 9726),
(10298, 9541, 9727), (10299, 9541, 9728), (10300, 9541, 9729), (10301, 9541, 9730), (10302, 9541, 9731),
(10303, 9541, 9733), (10304, 9541, 9735), (10305, 9541, 9737), (10306, 9541, 9739),
(10307, 9541, 9741), (10308, 9541, 9743), (10309, 9541, 9745), (10310, 9541, 9747), (10311, 9541, 9749),
-- ===== 营销服务权限（marketing）=====
-- 9511 alpha 租户管理员：活动 + 优惠券 全部（tenant + shop）
(10312, 9511, 9750), (10313, 9511, 9751), (10314, 9511, 9752), (10315, 9511, 9753),
(10316, 9511, 9754), (10317, 9511, 9755), (10318, 9511, 9756), (10319, 9511, 9757),
(10320, 9511, 9758), (10321, 9511, 9759), (10322, 9511, 9760), (10323, 9511, 9761),
(10324, 9511, 9762), (10325, 9511, 9763), (10326, 9511, 9764), (10327, 9511, 9765),
(10328, 9511, 9766), (10329, 9511, 9767),
-- 9512 alpha 租户运营：仅查询
(10330, 9512, 9754), (10331, 9512, 9755), (10332, 9512, 9764), (10333, 9512, 9765),
-- 9521 alpha 店铺管理员：活动 + 优惠券 shop 范围全部
(10334, 9521, 9751), (10335, 9521, 9753), (10336, 9521, 9755), (10337, 9521, 9757),
(10338, 9521, 9759), (10339, 9521, 9761), (10340, 9521, 9763), (10341, 9521, 9765),
(10342, 9521, 9767),
-- 9522 alpha 店铺只读：仅查询
(10343, 9522, 9755), (10344, 9522, 9765),
-- 9531 beta 租户管理员：全部（数据仅限租户 9102）
(10345, 9531, 9750), (10346, 9531, 9751), (10347, 9531, 9752), (10348, 9531, 9753),
(10349, 9531, 9754), (10350, 9531, 9755), (10351, 9531, 9756), (10352, 9531, 9757),
(10353, 9531, 9758), (10354, 9531, 9759), (10355, 9531, 9760), (10356, 9531, 9761),
(10357, 9531, 9762), (10358, 9531, 9763), (10359, 9531, 9764), (10360, 9531, 9765),
(10361, 9531, 9766), (10362, 9531, 9767),
-- 9541 beta 店铺管理员：shop 范围全部（店铺 9204）
(10363, 9541, 9751), (10364, 9541, 9753), (10365, 9541, 9755), (10366, 9541, 9757),
(10367, 9541, 9759), (10368, 9541, 9761), (10369, 9541, 9763), (10370, 9541, 9765),
(10371, 9541, 9767),
-- 9551 gamma 租户管理员：全部（租户已冻结，用于 40312 校验）
(10372, 9551, 9750), (10373, 9551, 9751), (10374, 9551, 9752), (10375, 9551, 9753),
(10376, 9551, 9754), (10377, 9551, 9755), (10378, 9551, 9756), (10379, 9551, 9757),
(10380, 9551, 9758), (10381, 9551, 9759), (10382, 9551, 9760), (10383, 9551, 9761),
(10384, 9551, 9762), (10385, 9551, 9763), (10386, 9551, 9764), (10387, 9551, 9765),
(10388, 9551, 9766), (10389, 9551, 9767);

-- ============================ 8. 成员-角色 ============================
INSERT INTO member_role (id, tenant_id, member_id, role_id) VALUES
(9901, 9101, 9401, 9511),  -- alpha_tenant_admin  → 租户管理员
(9902, 9101, 9402, 9521),  -- alpha_shop_mgr      → 店铺管理员
(9903, 9101, 9403, 9522),  -- alpha_shop_reader   → 店铺只读
(9904, 9101, 9404, 9512),  -- alpha_tenant_operator → 租户运营
(9905, 9101, 9405, 9521),  -- alpha_disabled      → 店铺管理员（成员已停用）
(9906, 9102, 9406, 9531),  -- beta_tenant_admin   → 贝塔租户管理员
(9907, 9103, 9407, 9551),  -- gamma_tenant_admin  → 伽马租户管理员
(9908, 9101, 9408, 9521);  -- alpha_shop_mgr_a3   → 店铺管理员（店铺已停用）

-- ============================ 9. 平台成员-角色 ============================
INSERT INTO platform_member_role (id, platform_member_id, role_id) VALUES
(9951, 9701, 9501),  -- platform_admin  → 平台超管
(9952, 9702, 9502);  -- platform_viewer → 平台只读
-- 9703 platform_norole 不分配任何角色

-- ============================ 10. 数据自检 ============================
-- 应返回 3 条：平台 / alpha 租户级 / alpha 店铺级 均按预期
SELECT 'tenant' AS tbl, COUNT(*) AS cnt FROM tenant WHERE id BETWEEN 9101 AND 9199
UNION ALL SELECT 'shop', COUNT(*) FROM shop WHERE id BETWEEN 9201 AND 9299
UNION ALL SELECT 'sys_user', COUNT(*) FROM sys_user WHERE id BETWEEN 9301 AND 9399
UNION ALL SELECT 'tenant_member', COUNT(*) FROM tenant_member WHERE id BETWEEN 9401 AND 9499
UNION ALL SELECT 'platform_member', COUNT(*) FROM platform_member WHERE id BETWEEN 9701 AND 9799
UNION ALL SELECT 'sys_role', COUNT(*) FROM sys_role WHERE id BETWEEN 9501 AND 9599
UNION ALL SELECT 'sys_permission', COUNT(*) FROM sys_permission WHERE id BETWEEN 9601 AND 9799
UNION ALL SELECT 'role_permission', COUNT(*) FROM role_permission WHERE id BETWEEN 9801 AND 19999
UNION ALL SELECT 'member_role', COUNT(*) FROM member_role WHERE id BETWEEN 9901 AND 9999
UNION ALL SELECT 'platform_member_role', COUNT(*) FROM platform_member_role WHERE id BETWEEN 9951 AND 9999;

-- 预期角色可见范围（层级边界）：
--   平台空间（tenant_id=0, scope_type=0）        → 9501, 9502
--   alpha 租户空间（tenant_id=9101, scope_type>=1）→ 9511, 9512, 9521, 9522
--   alpha 店铺空间（tenant_id=9101, scope_type=2） → 9521, 9522
SELECT id, tenant_id, role_code, scope_type, status
FROM sys_role
WHERE id BETWEEN 9501 AND 9599
ORDER BY tenant_id, scope_type, role_code;
