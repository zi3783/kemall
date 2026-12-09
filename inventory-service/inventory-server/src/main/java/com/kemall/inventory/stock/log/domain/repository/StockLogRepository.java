package com.kemall.inventory.stock.log.domain.repository;

import com.kemall.inventory.stock.log.domain.model.StockLog;

import java.util.List;

/**
 * 库存流水仓储端口（append-only：仅追加与查询，不提供修改 / 删除）。
 */
public interface StockLogRepository {

    /**
     * 追加单条流水。
     */
    void append(StockLog log);

    /**
     * 批量追加流水（单次上限 100 条，防 OOM 与超大 SQL）。
     */
    void appendAll(List<StockLog> logs);

    /**
     * 按 SKU 维度分页查询流水（库存归属店铺 + SKU）。
     */
    List<StockLog> findBySku(long tenantId, long stockShopId, long skuId, long page, long size);

    long countBySku(long tenantId, long stockShopId, long skuId);

    /**
     * 按仓库分页查询流水。
     */
    List<StockLog> findByWarehouse(long tenantId, long warehouseId, long page, long size);

    long countByWarehouse(long tenantId, long warehouseId);

    /**
     * 按业务单号查询流水。
     */
    List<StockLog> findByBizNo(long tenantId, long shopId, String bizType, String bizNo);

    /**
     * 按操作编号查询流水。
     */
    List<StockLog> findByOperationNo(long tenantId, String operationNo);

    /**
     * 按操作类型分页查询流水。
     */
    List<StockLog> findByOperationType(long tenantId, String operationType, long page, long size);

    long countByOperationType(long tenantId, String operationType);

    /**
     * 按操作结果分页查询流水（JOIN stock_operation 按操作状态过滤）。
     */
    List<StockLog> findByOperationResult(long tenantId, int status, long page, long size);

    long countByOperationResult(long tenantId, int status);
}
