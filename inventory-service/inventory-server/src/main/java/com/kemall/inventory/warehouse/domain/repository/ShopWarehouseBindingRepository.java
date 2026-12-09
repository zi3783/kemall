package com.kemall.inventory.warehouse.domain.repository;

import com.kemall.inventory.warehouse.domain.model.ShopWarehouseBinding;
import com.kemall.inventory.warehouse.domain.model.ShopWarehouseView;

import java.util.List;
import java.util.Optional;

/**
 * 店铺仓库绑定仓储端口。
 */
public interface ShopWarehouseBindingRepository {

    Optional<ShopWarehouseBinding> findById(long tenantId, long shopId, long bindingId);

    Optional<ShopWarehouseBinding> findByShopAndWarehouse(long tenantId, long shopId, long warehouseId);

    void insert(ShopWarehouseBinding binding);

    void update(ShopWarehouseBinding binding);

    /**
     * 清除该店铺当前所有默认标记。
     */
    void clearDefault(long tenantId, long shopId);

    /**
     * 查询店铺可用仓库：绑定启用且仓库启用，按优先级升序。
     */
    List<ShopWarehouseView> findAvailable(long tenantId, long shopId);

    /**
     * 查询店铺默认仓库：绑定启用、仓库启用且标记默认。
     */
    Optional<ShopWarehouseView> findDefault(long tenantId, long shopId);

    /**
     * 获取店铺维度的默认仓库串行锁（Redisson 分布式锁，跨实例生效）。
     *
     * @throws com.kemall.inventory.warehouse.domain.exception.WarehouseBusinessException 锁超时
     */
    void acquireDefaultLock(long tenantId, long shopId);

    /**
     * 释放默认仓库串行锁（仅当前线程持有时释放）。
     */
    void releaseDefaultLock(long tenantId, long shopId);
}
