package com.kemall.inventory.stock.domain.gateway;

import com.kemall.inventory.stock.domain.model.SkuOwnershipView;

import java.util.Collection;
import java.util.Map;

/**
 * 商品目录查询端口（Domain 层防防腐接口）。
 *
 * <p>库存初始化 / 入库 / 调整前，用于批量校验 SKU 的租户归属与店铺经营权限。</p>
 */
public interface ProductCatalogGateway {

    /**
     * 批量查询 SKU 归属视图；返回 key 为 skuId。
     *
     * <p>已删除或查询不到的 SKU 不会出现在结果中。</p>
     */
    Map<Long, SkuOwnershipView> getOwnershipViews(Collection<Long> skuIds);
}
