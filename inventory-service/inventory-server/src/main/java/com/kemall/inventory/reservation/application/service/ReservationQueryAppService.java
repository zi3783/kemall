package com.kemall.inventory.reservation.application.service;

import com.kemall.inventory.api.dto.reservation.ReservationInfo;
import com.kemall.inventory.api.dto.reservation.ReservationItemInfo;
import com.kemall.inventory.reservation.domain.exception.ReservationBusinessException;
import com.kemall.inventory.reservation.domain.exception.ReservationErrorCode;
import com.kemall.inventory.reservation.domain.model.StockReservation;
import com.kemall.inventory.reservation.domain.model.StockReservationItem;
import com.kemall.inventory.reservation.domain.repository.ReservationItemRepository;
import com.kemall.inventory.reservation.domain.repository.ReservationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 预占查询应用服务：按订单号、预占编号、明细查询。
 */
@Service
@RequiredArgsConstructor
public class ReservationQueryAppService {

    private final ReservationRepository reservationRepository;

    private final ReservationItemRepository itemRepository;

    /**
     * 按订单号查询预占（含明细）。
     */
    @Transactional(readOnly = true)
    public ReservationInfo byOrderNo(long tenantId, long shopId, String orderNo) {
        StockReservation reservation = reservationRepository.findByOrderNo(tenantId, shopId, orderNo)
                .orElseThrow(() -> new ReservationBusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND));
        return toInfo(reservation);
    }

    /**
     * 按预占编号查询预占（含明细）。
     */
    @Transactional(readOnly = true)
    public ReservationInfo byReservationNo(long tenantId, String reservationNo) {
        StockReservation reservation = reservationRepository.findByReservationNo(tenantId, reservationNo)
                .orElseThrow(() -> new ReservationBusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND));
        return toInfo(reservation);
    }

    /**
     * 统计已过期的预占中记录数量，供监控端点使用（全租户，不区分店铺）。
     */
    @Transactional(readOnly = true)
    public long countExpired() {
        return reservationRepository.countExpiredReservations();
    }

    /**
     * 查询预占分配明细。
     */
    @Transactional(readOnly = true)
    public List<ReservationItemInfo> items(long tenantId, String reservationNo) {
        StockReservation reservation = reservationRepository.findByReservationNo(tenantId, reservationNo)
                .orElseThrow(() -> new ReservationBusinessException(ReservationErrorCode.RESERVATION_NOT_FOUND));
        return itemRepository.findByReservationId(tenantId, reservation.getId())
                .stream().map(this::toItemInfo).toList();
    }

    private ReservationInfo toInfo(StockReservation reservation) {
        List<StockReservationItem> items =
                itemRepository.findByReservationId(reservation.getTenantId(), reservation.getId());
        return ReservationInfo.builder()
                .id(reservation.getId())
                .tenantId(reservation.getTenantId())
                .shopId(reservation.getShopId())
                .reservationNo(reservation.getReservationNo())
                .orderNo(reservation.getOrderNo())
                .status(reservation.getStatus() == null ? null : reservation.getStatus().code())
                .expireAt(reservation.getExpireAt())
                .reservedAt(reservation.getReservedAt())
                .deductedAt(reservation.getDeductedAt())
                .releasedAt(reservation.getReleasedAt())
                .expiredAt(reservation.getExpiredAt())
                .createdAt(reservation.getCreatedAt())
                .items(items.stream().map(this::toItemInfo).toList())
                .build();
    }

    private ReservationItemInfo toItemInfo(StockReservationItem item) {
        return ReservationItemInfo.builder()
                .id(item.getId())
                .orderLineNo(item.getOrderLineNo())
                .stockId(item.getStockId())
                .skuId(item.getSkuId())
                .warehouseId(item.getWarehouseId())
                .shopId(item.getShopId())
                .quantity(item.getQuantity())
                .createdAt(item.getCreatedAt())
                .build();
    }
}
