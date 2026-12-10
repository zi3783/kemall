package com.kemall.inventory.stock.domain.repository;

import com.kemall.inventory.stock.domain.model.InventoryStock;
import com.kemall.inventory.stock.domain.model.StockKey;

import java.util.List;
import java.util.Optional;

/**
 * 库存聚合根仓储端口。
 */
public interface StockRepository {

    /**
     * 按唯一键查询库存。
     */
    Optional<InventoryStock> find(StockKey key);

    /**
     * 按唯一键加行锁查询（FOR UPDATE）。
     */
    Optional<InventoryStock> findForUpdate(StockKey key);

    /**
     * 按主键查询。
     */
    Optional<InventoryStock> findById(long tenantId, long stockId);

    /**
     * 幂等初始化：同键已存在时不修改数据；返回是否实际插入。
     */
    boolean insertIgnore(InventoryStock stock);

    /**
     * 入库：实物在库原子累加（无条件，行锁保证并发），版本递增。
     *
     * @return 受影响行数
     */
    int inboundByQty(StockKey key, long quantity);

    /**
     * 调整：实物在库原子增量，条件保证调整后 {@code on_hand >= reserved + safety}。
     *
     * @return 受影响行数；0 表示库存不存在或可用量不足（由调用方结合查询区分）
     */
    int adjustByQty(StockKey key, long delta);

    /**
     * 预占：预占量原子累加，条件保证可用量足以覆盖本次预占。
     *
     * @return 受影响行数；0 表示库存不存在或可用量不足
     */
    int reserveByQty(StockKey key, long quantity);

    /**
     * 扣减：实物与预占同时减少，条件保证预占量足够。
     *
     * @return 受影响行数；0 表示库存不存在或预占量不足
     */
    int deductByQty(StockKey key, long quantity);

    /**
     * 释放：仅减少预占量，条件保证预占量足够。
     *
     * @return 受影响行数；0 表示库存不存在或预占量不足
     */
    int releaseByQty(StockKey key, long quantity);

    /**
     * 候选库存查询：按仓库集合 + SKU 集合取库存行（单条 IN SQL，防 N+1）。
     */
    List<InventoryStock> findByWarehousesAndSkus(long tenantId, List<Long> warehouseIds, List<Long> skuIds);

    /**
     * 按主键更新安全库存与版本（乐观锁）。
     *
     * @return 受影响行数；0 表示并发冲突
     */
    int updateSafetyWithVersion(InventoryStock stock);

    /**
     * 批量按 SKU 查询跨仓明细（单条 IN SQL，防 N+1）。
     */
    List<InventoryStock> findBySkus(long tenantId, long shopId, List<Long> skuIds);

    /**
     * 按 SKU 维度查询（租户 + 归属店铺 + SKU，跨仓明细）。
     */
    List<InventoryStock> findBySku(long tenantId, long shopId, long skuId);

    /**
     * 单 SKU 店铺可见库存（C 端）：店铺级 + 同租户共享级。
     */
    List<InventoryStock> findVisibleBySku(long tenantId, long shopId, long skuId);

    /**
     * 批量 SKU 店铺可见库存（C 端，单条 IN SQL）：店铺级 + 同租户共享级。
     */
    List<InventoryStock> findVisibleBySkus(long tenantId, long shopId, List<Long> skuIds);

    /**
     * 按仓库分页查询。
     */
    List<InventoryStock> findByWarehouse(long tenantId, long shopId, long warehouseId, long page, long size);

    long countByWarehouse(long tenantId, long shopId, long warehouseId);

    /**
     * 按店铺分页查询。
     */
    List<InventoryStock> findByShop(long tenantId, long shopId, long page, long size);

    long countByShop(long tenantId, long shopId);
}
