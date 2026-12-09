package com.kemall.inventory.reservation.domain.repository;

import com.kemall.inventory.reservation.domain.model.StockReservation;

import java.util.Optional;

/**
 * 预占聚合根仓储端口。
 */
public interface ReservationRepository {

    /**
     * 按预占编号查询。
     */
    Optional<StockReservation> findByReservationNo(long tenantId, String reservationNo);

    /**
     * 按订单号查询（同租户同店铺唯一预占）。
     */
    Optional<StockReservation> findByOrderNo(long tenantId, long shopId, String orderNo);

    /**
     * 按预占编号加行锁查询（FOR UPDATE，串行化状态迁移）。
     */
    Optional<StockReservation> findByReservationNoForUpdate(long tenantId, String reservationNo);

    /**
     * 落库一条预占主记录。
     */
    StockReservation save(StockReservation reservation);

    /**
     * 更新预占状态与时间戳（租户 + 主键范围）。
     */
    void update(StockReservation reservation);
}
