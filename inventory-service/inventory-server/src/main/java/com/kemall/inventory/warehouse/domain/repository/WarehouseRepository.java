package com.kemall.inventory.warehouse.domain.repository;

import com.kemall.common.contract.result.PageResult;
import com.kemall.inventory.warehouse.domain.model.Warehouse;
import com.kemall.inventory.warehouse.domain.model.WarehouseQuery;

import java.util.Optional;

/**
 * 仓库聚合根仓储端口。
 */
public interface WarehouseRepository {

    /**
     * 按租户 + 仓库 ID 查询（不限制归属店铺，供绑定校验使用）。
     */
    Optional<Warehouse> findById(long tenantId, long warehouseId);

    /**
     * 按租户 + 归属店铺 + 仓库 ID 查询（供仓库自身管理使用）。
     */
    Optional<Warehouse> findOwned(long tenantId, long shopId, long warehouseId);

    /**
     * 新增仓库；编码唯一键冲突时抛业务异常。
     */
    void insert(Warehouse warehouse);

    /**
     * 更新仓库基础信息；不存在时抛业务异常。
     */
    void update(Warehouse warehouse);

    /**
     * 分页查询。
     */
    PageResult<Warehouse> findPage(WarehouseQuery query, long page, long size);
}
