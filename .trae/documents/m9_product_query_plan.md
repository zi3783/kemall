# M9 商品查询（后台）实施规划 —— product-service

> 范围：仅 product-service。M9 = 9.1 商家后台查询 + 9.2 平台后台查询。
> 9.3 消费者查询与 ES 检索整体留到 M10，本阶段不新建服务、不改 DDL、不引入同步链路。
> 仅编译验证，不启动服务、不运行测试。

---

## 一、现状调研结论

### 1.1 已有能力（M1–M8 沉淀）
- **商家 SPU 列表**：[ShopSpuController.page](file:///d:/develop/code/kemall/product-service/product-server/src/main/java/com/kemall/product/spu/controller/ShopSpuController.java#L37-L48) 已支持 `keyword`(spu_name/spu_code like)、`status`、`brandId`、`categoryId`、分页；排序固定 `updated_at desc, id desc`。
  - 实现：[SpuAppService.page](file:///d:/develop/code/kemall/product-service/product-server/src/main/java/com/kemall/product/spu/application/service/SpuAppService.java#L45-L63) → [SpuRepositoryImpl.findPage/count](file:///d:/develop/code/kemall/product-service/product-server/src/main/java/com/kemall/product/spu/infrastructure/persistence/repository/SpuRepositoryImpl.java#L36-L70)。
  - `categoryId` 已有处理方式：先经 `spuCategoryRepository.findSpuIdsByCategory` 反查 spuId 集合，再 `IN` 过滤——`skuCode` 可复用同一套路。
- **商家详情**：`GET /v1/shop/spus/{spuId}` 已满足。
- **商家 SKU 列表**：`GET /v1/shop/spus/{spuId}/skus` 已满足（status/keyword）。
- **平台端先例**：[PlatformBrandController](file:///d:/develop/code/kemall/product-service/product-server/src/main/java/com/kemall/product/brand/controller/PlatformBrandController.java) 路径 `/v1/platform/brands`、权限 `product:platform:brand:*`、作用域 `BrandScopeFactory.requirePlatform()`。
- **平台分类/属性**同样有 `/v1/platform/*` 先例。

### 1.2 分页与作用域基类
- [PageQuery](file:///d:/develop/code/kemall/common/common-contract/src/main/java/com/kemall/common/contract/result/PageQuery.java)（page/size，size≤200）/ [PageResult](file:///d:/develop/code/kemall/common/common-contract/src/main/java/com/kemall/common/contract/result/PageResult.java) 已统一。
- [WorkspaceContexts](file:///d:/develop/code/kemall/common/common-security/src/main/java/com/kemall/common/security/model/WorkspaceContexts.java)：`requireShop()` / `isPlatformWorkspace()`。
- 商家作用域：`SpuScopeFactory.requireShop()`；平台作用域：参照 `BrandScopeFactory.requirePlatform()`。

### 1.3 DDL 关键字段（`D:\_win_desktop\sql\v2\product_db.sql`）
| 表 | 查询相关字段 | 索引 |
| --- | --- | --- |
| `product_spu` | id, tenant_id, shop_id, spu_code, spu_name, subtitle, brand_id, main_image, product_status(0/1/2), version, published_at, deleted, created_at, updated_at | idx_spu_shop_status(tenant,shop,status,deleted,updated_at)、idx_spu_brand |
| `product_sku` | id, tenant_id, shop_id, spu_id, sku_code, status, deleted | idx_sku_spu、uk_sku_shop_code |
| `product_spu_category` | spu_id, category_id, category_type, tenant_id, shop_id | idx_category_spu |

**注意**：DDL 无销量字段 → 后台排序只支持 updatedAt/createdAt/publishedAt，不支持销量。

---

## 二、M9 范围与接口映射

### 2.1 商家后台查询（9.1）—— 增强现有接口
| 清单项 | 实现 |
| --- | --- |
| 商家商品列表 | `GET /v1/shop/spus`（扩展参数） |
| 商品名称搜索 | `keyword`（匹配 spu_name，保留兼容） |
| SPU 编码搜索 | `keyword`（已含 spu_code like）；另提供精确 `spuCode`（可选） |
| SKU 编码搜索 | **新增** `skuCode` → 反查 product_sku 得 spuId 集合 |
| 分类筛选 | `categoryId`（已有） |
| 品牌筛选 | `brandId`（已有） |
| 商品状态筛选 | `status`（已有） |
| 创建时间筛选 | **新增** `createdFrom` / `createdTo` |
| 更新时间筛选 | **新增** `updatedFrom` / `updatedTo` |
| 分页 | `page` / `size`（已有） |
| 排序 | **新增** `sortBy`(updatedAt\|createdAt\|publishedAt) / `sortDir`(asc\|desc)，默认 updatedAt desc |
| 商品详情 | `GET /v1/shop/spus/{spuId}`（已有） |
| SKU 列表 | `GET /v1/shop/spus/{spuId}/skus`（已有） |

### 2.2 平台后台查询（9.2）—— 新建 Controller
| 清单项 | 实现 |
| --- | --- |
| 全平台商品列表 | `GET /v1/platform/spus` |
| 租户筛选 | `tenantId`（可选，空=全部） |
| 店铺筛选 | `shopId`（可选） |
| SPU 搜索 | `keyword` / `spuCode` |
| SKU 搜索 | `skuCode` |
| 分类筛选 | `categoryId` |
| 品牌筛选 | `brandId` |
| 商品状态筛选 | `status` |
| 分页 | `page` / `size` |
| 商品详情 | `GET /v1/platform/spus/{spuId}`（跨租户，校验平台空间） |
| 商品审核/运营查询 | **V1 不做**（DDL 无审核字段，清单标注「若需要」） |

### 2.3 本阶段明确不做
- 9.3 消费者查询（全部）。
- ES / data-sync-service / search-service / Canal。
- 任何 DDL 变更。

---

## 三、关键设计决策

1. ✅ **商家列表在原接口上扩展参数**，不新增路径，新增参数全部可选且默认值保持现有行为（向后兼容）。
2. ✅ **SKU 编码筛选复用 categoryId 的"反查 spuId 集合 + IN"模式**，不写 JOIN，避免改动现有查询结构。
3. ✅ **平台列表跨租户查询**：新建平台专用仓储方法，`tenantId`/`shopId` 为可选条件（不强制 eq），与商家查询分离，防止商家查询误放开隔离。
4. ✅ **排序字段白名单**：`sortBy` 用枚举校验后映射到固定列，`sortDir` 仅 asc/desc，**禁止拼接未校验字段**（防注入）。
5. ✅ **平台详情返回 `PlatformSpuInfo`**（含 tenantId/shopId 便于识别归属），不污染商家 `SpuInfo`。
6. ✅ 平台入口校验 `isPlatformWorkspace()`，非平台空间拒绝。

---

## 四、文件与模块清单

### 4.1 product-api 新增
```
product-api/src/main/java/com/kemall/product/api/dto/query/
  PlatformSpuInfo.java        # 平台列表/详情 VO（+ tenantId/shopId）
```

### 4.2 product-server 新增
```
product-server/src/main/java/com/kemall/product/query/
  controller/PlatformSpuController.java          # /v1/platform/spus
  application/service/SpuQueryAppService.java    # shopPage / platformPage / platformGet
  application/support/SpuSortResolver.java       # sortBy/sortDir 白名单解析
  domain/exception/QueryErrorCode.java           # 30301-30303
  domain/exception/QueryBusinessException.java
```

### 4.3 product-server 修改
| 文件 | 改动 |
| --- | --- |
| [ShopSpuController](file:///d:/develop/code/kemall/product-service/product-server/src/main/java/com/kemall/product/spu/controller/ShopSpuController.java#L37-L48) | page 增加 skuCode/时间范围/sortBy/sortDir 参数，委托 `SpuQueryAppService.shopPage` |
| [SpuAppService](file:///d:/develop/code/kemall/product-service/product-server/src/main/java/com/kemall/product/spu/application/service/SpuAppService.java#L45-L63) | `page` 扩展签名或迁移到 query 服务（保留兼容） |
| [SpuRepository](file:///d:/develop/code/kemall/product-service/product-server/src/main/java/com/kemall/product/spu/domain/repository/SpuRepository.java) | 商家 findPage/count 扩展参数；新增平台 findPlatformPage/count/findByIdGlobal |
| [SpuRepositoryImpl](file:///d:/develop/code/kemall/product-service/product-server/src/main/java/com/kemall/product/spu/infrastructure/persistence/repository/SpuRepositoryImpl.java) | 实现上述；复用 buildQuery，平台版 tenant/shop 改为可选 |
| `SkuRepository` / `SkuRepositoryImpl` | 新增 `findSpuIdsBySkuCode`（反查，供商家+平台共用） |

### 4.4 数据与权限 SQL
| 文件 | 改动 |
| --- | --- |
| `iam-service/sql/permission_test_data.sql` | 新增 `product:platform:spu:list`(9715) / `product:platform:spu:read`(9716)，分配给 platform_admin / platform_viewer；role_permission 从 10176 起 |
| `product-service/sql/product_test_data.sql` | 头部测试矩阵续编 M9 一项（后台查询样本） |

### 4.5 不动
- 现有写模型接口、DDL、废弃 `kemall-*` 目录、网关配置（后台接口走登录+权限，无需白名单）。

---

## 五、实施步骤（依赖顺序）

1. **错误码**：`QueryErrorCode`（30301 排序字段非法 / 30302 时间区间非法 / 30303 查询参数非法）+ `QueryBusinessException`，实现 `httpStatus()`（30xxx 段不可按码段推导）。
2. **排序解析**：`SpuSortResolver` 白名单（updatedAt/createdAt/publishedAt × asc/desc）。
3. **product-api**：`PlatformSpuInfo`。
4. **仓储扩展**：
   - `SkuRepository.findSpuIdsBySkuCode(tenantId, shopId, skuCode)`（商家）；平台版不限 tenant/shop。
   - `SpuRepository` 商家 findPage/count 增加 skuIds、时间范围、排序参数。
   - `SpuRepository` 新增平台 findPlatformPage/count/findByIdGlobal。
5. **SpuQueryAppService**：
   - `shopPage(...)`：校验 status/时间区间/排序 → skuCode 反查 → 分页查询 → 转 `SpuInfo`。
   - `platformPage(...)`：校验平台空间 → 同上 → 转 `PlatformSpuInfo`。
   - `platformGet(spuId)`：校验平台空间 + 存在性（不存在抛 30101）。
6. **PlatformSpuController**：`GET /v1/platform/spus`、`GET /v1/platform/spus/{spuId}`，`@PreAuthorize` 平台 SPU 权限。
7. **改造 ShopSpuController.page**：新参数接入，向后兼容。
8. **权限/测试数据 SQL**。
9. **编译验证**。

---

## 六、验证

1. 编译：`mvn -B -q -pl product-service/product-server -am -DskipTests compile`（在 `d:\develop\code\kemall`）。
2. 隔离核对：商家查询强制 `tenant_id`+`shop_id`；平台查询仅按可选参数过滤，且入口校验平台空间。
3. 排序白名单：`sortBy` 非法值抛 30301，不进入 SQL。
4. 兼容性：原有 `keyword/status/brandId/categoryId/page/size` 语义不变。
5. 权限 SQL：9715/9716 已插入并分配，role_permission 从 10176 起不与现有冲突。
6. 软删：所有查询经 MyBatis-Plus 自动过滤 `deleted=0`（BaseMapper/Wrapper 路径）。

---

## 七、风险与应对

| 风险 | 应对 |
| --- | --- |
| 扩展参数破坏现有前端 | 新参数全部可选 + 默认值保持现状 |
| 平台查询误放开租户隔离 | 平台查询独立仓储方法，不与商家共用 eq 条件 |
| 排序 SQL 注入 | `SpuSortResolver` 白名单映射固定列 |
| skuCode 反查产生大 IN 集合 | 与现有 categoryId 同策略，V1 可接受；必要时改 EXISTS |
| 时间参数格式不一致 | 统一 `@DateTimeFormat(pattern="yyyy-MM-dd HH:mm:ss")`，文档标注 |
| 平台详情跨租户越权 | 入口强制 `isPlatformWorkspace()` + 权限 `product:platform:spu:read` |

---

## 八、错误码（product 查询段 30300）

| 码 | 含义 |
| --- | --- |
| 30301 | 排序字段非法（SORT_FIELD_INVALID） |
| 30302 | 时间区间非法（TIME_RANGE_INVALID，from>to） |
| 30303 | 查询参数非法（QUERY_PARAM_INVALID） |

> 下一段可用 30304 起（M10 消费者查询）。

---

## 九、请审批

确认后我按第五节顺序实施，仅做 product-service 后台查询（9.1 + 9.2），不触碰 9.3、ES 与数据同步。
