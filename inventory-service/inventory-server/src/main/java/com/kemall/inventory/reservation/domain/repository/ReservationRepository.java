package com.kemall.inventory.reservation.domain.repository;

import com.kemall.inventory.reservation.domain.model.StockReservation;

import java.util.List;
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
     * 按订单号加行锁查询（TCC Confirm/Cancel 串行化状态迁移）。
     */
    Optional<StockReservation> findByOrderNoForUpdate(long tenantId, long shopId, String orderNo);

    /**
     * 落库一条预占主记录。
     */
    StockReservation save(StockReservation reservation);

    /**
     * 更新预占状态与时间戳（租户 + 主键范围）。
     */
    void update(StockReservation reservation);

    /**
     * 游标分页扫描已过期的预占中记录（status=1, expire_at < now）。
     *
     * @param lastId 上一批最大 id，首次传 0
     * @param limit  单批上限
     */
    List<StockReservation> scanExpiredReservations(long lastId, int limit);

    /**
     * 统计已过期的预占中记录数量，供监控端点使用。
     */
    long countExpiredReservations();
}
