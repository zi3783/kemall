package com.kemall.inventory.warehouse.domain.service;

import com.kemall.inventory.warehouse.domain.exception.BindingErrorCode;
import com.kemall.inventory.warehouse.domain.exception.WarehouseBusinessException;
import com.kemall.inventory.warehouse.domain.model.Warehouse;
import com.kemall.inventory.warehouse.domain.model.WarehouseStatus;

/**
 * 仓库领域规则：归属与授权校验（纯逻辑，无框架依赖）。
 */
public final class WarehouseDomainService {

    private WarehouseDomainService() {
    }

    /**
     * 校验仓库是否可被指定店铺绑定使用。
     *
     * <ul>
     *     <li>绑定店铺必须为正数店铺；</li>
     *     <li>店铺私有仓库只能绑定给其归属店铺；</li>
     *     <li>已停用的仓库不可绑定。</li>
     * </ul>
     */
    public static void assertBindable(Warehouse warehouse, long bindingShopId) {
        if (bindingShopId <= 0) {
            throw new WarehouseBusinessException(BindingErrorCode.BINDING_SHOP_REQUIRED);
        }
        if (!warehouse.isTenantShared() && !warehouse.ownedBy(bindingShopId)) {
            throw new WarehouseBusinessException(BindingErrorCode.BINDING_OWNERSHIP_DENIED);
        }
        if (warehouse.getStatus() == WarehouseStatus.DISABLED) {
            throw new WarehouseBusinessException(BindingErrorCode.BINDING_WAREHOUSE_DISABLED);
        }
    }
}
