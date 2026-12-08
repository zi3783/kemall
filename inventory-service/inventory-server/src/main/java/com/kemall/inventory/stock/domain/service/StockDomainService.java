package com.kemall.inventory.stock.domain.service;

import com.kemall.inventory.stock.domain.exception.StockBusinessException;
import com.kemall.inventory.stock.domain.exception.StockErrorCode;
import com.kemall.inventory.stock.domain.model.SkuOwnershipView;
import com.kemall.inventory.stock.domain.model.StockKey;
import com.kemall.inventory.warehouse.domain.model.Warehouse;

import java.util.Map;

/**
 * 库存领域规则：SKU 归属与仓库归属校验（纯逻辑，无框架依赖）。
 */
public final class StockDomainService {

    private StockDomainService() {
    }

    /**
     * 校验 SKU 租户归属及店铺经营权限。
     *
     * <ul>
     *     <li>SKU 必须存在且归属当前租户；</li>
     *     <li>店铺私有库存（shopId&gt;0）：SKU 必须归属该店铺或为租户共用商品（shopId=0）；</li>
     *     <li>租户共享库存（shopId=0）：SKU 必须为租户共用商品或归属本租户任意店铺。</li>
     * </ul>
     */
    public static void assertSkuUsable(SkuOwnershipView sku, long tenantId, long stockShopId) {
        if (sku == null || sku.tenantId() == null || sku.tenantId() != tenantId) {
            throw new StockBusinessException(StockErrorCode.STOCK_SKU_INVALID);
        }
        long skuShopId = sku.shopId() == null ? 0L : sku.shopId();
        if (stockShopId > 0 && skuShopId > 0 && skuShopId != stockShopId) {
            throw new StockBusinessException(StockErrorCode.STOCK_SKU_INVALID);
        }
    }

    /**
     * 校验仓库归属与库存归属一致。
     */
    public static void assertWarehouseMatches(Warehouse warehouse, StockKey key) {
        if (warehouse == null) {
            throw new StockBusinessException(StockErrorCode.STOCK_NOT_FOUND);
        }
        boolean sameOwner = warehouse.getTenantId() != null
                && warehouse.getTenantId() == key.tenantId()
                && warehouse.getShopId() != null
                && warehouse.getShopId() == key.shopId();
        if (!sameOwner) {
            throw new StockBusinessException(StockErrorCode.STOCK_WAREHOUSE_MISMATCH);
        }
    }
}
