package com.kemall.inventory.reservation.domain.repository;

import com.kemall.inventory.reservation.domain.model.StockReservationItem;

import java.util.List;

/**
 * 预占明细仓储端口。
 */
public interface ReservationItemRepository {

    /**
     * 按预占主记录查询明细（原始分配快照）。
     */
    List<StockReservationItem> findByReservationId(long tenantId, long reservationId);

    /**
     * 批量插入明细（单次上限 100 条，超过由调用方分批）。
     */
    void insertAll(List<StockReservationItem> items);
}
