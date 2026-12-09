package com.kemall.inventory.stock.domain.service;

import com.kemall.inventory.stock.domain.exception.StockBusinessException;
import com.kemall.inventory.stock.domain.exception.StockErrorCode;
import com.kemall.inventory.stock.domain.model.SkuOwnershipView;
import com.kemall.inventory.warehouse.domain.model.Warehouse;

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
     * 校验仓库可被当前操作作用域使用。
     *
     * <p>库存归属以仓库归属为准（DB 复合外键要求 {@code inventory_stock.shop_id = warehouse.shop_id}），
     * 操作店铺来自登录上下文，二者分离：</p>
     * <ul>
     *     <li>租户级用户（{@code operatingShopId=0}）：使用租户共享仓库（{@code warehouse.shop_id=0}）；</li>
     *     <li>店铺级用户（{@code operatingShopId>0}）：使用本店铺自有仓库（{@code warehouse.shop_id=operatingShopId}）。</li>
     * </ul>
     */
    public static void assertWarehouseOperable(Warehouse warehouse, long tenantId, long operatingShopId) {
        if (warehouse == null) {
            throw new StockBusinessException(StockErrorCode.STOCK_NOT_FOUND);
        }
        boolean sameTenant = warehouse.getTenantId() != null && warehouse.getTenantId() == tenantId;
        long ownerShopId = warehouse.getShopId() == null ? 0L : warehouse.getShopId();
        if (!sameTenant || ownerShopId != operatingShopId) {
            throw new StockBusinessException(StockErrorCode.STOCK_WAREHOUSE_MISMATCH);
        }
    }
}
