package com.kemall.aftersale.stock.domain.repository;

import com.kemall.aftersale.stock.domain.model.AftersaleInventoryRecord;

import java.util.List;

/**
 * 售后库存操作关联仓储端口。
 */
public interface AftersaleInventoryRecordRepository {

    void save(AftersaleInventoryRecord record);

    void update(AftersaleInventoryRecord record);

    /**
     * 按库存操作单号查询（幂等重放定位）。
     */
    java.util.Optional<AftersaleInventoryRecord> findByOperationNo(long tenantId, String inventoryOperationNo);

    /**
     * 售后单入库记录列表。
     */
    List<AftersaleInventoryRecord> findByAftersale(long tenantId, long shopId, long aftersaleId);
}
