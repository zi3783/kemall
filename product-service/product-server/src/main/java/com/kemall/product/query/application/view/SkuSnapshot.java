package com.kemall.product.query.application.view;

/**
 * SKU 快照视图——application 层编排 {@code SkuRepository} 和 {@code SpuRepository}
 * 聚合出的内部 DTO，供 RPC/HTTP 入口适配器映射成对外契约。
 *
 * <p>已删除/不存在的 SKU 不出现在结果中，调用方据此判定失效。</p>
 */
public record SkuSnapshot(
        Long skuId,
        Long spuId,
        Long tenantId,
        Long shopId,
        String skuName,
        String specJson,
        Long salePrice,
        String currency,
        Integer skuStatus,
        String spuName,
        String mainImage,
        /** 0 草稿 / 1 上架 / 2 下架；null 表示 SPU 不存在或已删除 */
        Integer spuStatus,
        Long spuTenantId,
        Long spuShopId,
        /** SPU 主类目（平台类目优先），供营销计算匹配分类范围 */
        Long categoryId,
        /** SPU 品牌 */
        Long brandId,
        /** 销售模式：1 普通销售 2 秒杀专供 */
        Integer saleMode
) {
}
