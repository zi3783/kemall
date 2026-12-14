package com.kemall.inventory.reservation.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.inventory.reservation.domain.model.ReservationStatus;
import com.kemall.inventory.reservation.domain.model.StockReservation;
import com.kemall.inventory.reservation.domain.repository.ReservationRepository;
import com.kemall.inventory.reservation.infrastructure.persistence.entity.StockReservationPO;
import com.kemall.inventory.reservation.infrastructure.persistence.mapper.StockReservationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 预占聚合根仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class StockReservationRepositoryImpl implements ReservationRepository {

    private final StockReservationMapper reservationMapper;

    @Override
    public Optional<StockReservation> findByReservationNo(long tenantId, String reservationNo) {
        return Optional.ofNullable(reservationMapper.selectByReservationNo(tenantId, reservationNo))
                .map(this::toDomain);
    }

    @Override
    public Optional<StockReservation> findByOrderNo(long tenantId, long shopId, String orderNo) {
        return Optional.ofNullable(reservationMapper.selectByOrderNo(tenantId, shopId, orderNo))
                .map(this::toDomain);
    }

    @Override
    public Optional<StockReservation> findByReservationNoForUpdate(long tenantId, String reservationNo) {
        return Optional.ofNullable(reservationMapper.selectByReservationNoForUpdate(tenantId, reservationNo))
                .map(this::toDomain);
    }

    @Override
    public Optional<StockReservation> findByOrderNoForUpdate(long tenantId, long shopId, String orderNo) {
        return Optional.ofNullable(reservationMapper.selectByOrderNoForUpdate(tenantId, shopId, orderNo))
                .map(this::toDomain);
    }

    @Override
    public StockReservation save(StockReservation reservation) {
        StockReservationPO po = toPO(reservation);
        if (po.getId() == null) {
            po.setId(IdWorker.getId());
        }
        reservationMapper.insert(po);
        reservation.setId(po.getId());
        reservation.setCreatedAt(po.getCreatedAt());
        reservation.setUpdatedAt(po.getUpdatedAt());
        return reservation;
    }

    @Override
    public void update(StockReservation reservation) {
        reservationMapper.update(null, Wrappers.<StockReservationPO>lambdaUpdate()
                .eq(StockReservationPO::getTenantId, reservation.getTenantId())
                .eq(StockReservationPO::getId, reservation.getId())
                .set(StockReservationPO::getStatus, reservation.getStatus() == null
                        ? null : reservation.getStatus().code())
                .set(StockReservationPO::getDeductedAt, reservation.getDeductedAt())
                .set(StockReservationPO::getReleasedAt, reservation.getReleasedAt())
                .set(StockReservationPO::getExpiredAt, reservation.getExpiredAt()));
    }

    @Override
    public List<StockReservation> scanExpiredReservations(long lastId, int limit) {
        return reservationMapper.scanExpired(lastId, limit).stream().map(this::toDomain).toList();
    }

    @Override
    public long countExpiredReservations() {
        return reservationMapper.countExpired();
    }

    private StockReservationPO toPO(StockReservation reservation) {
        StockReservationPO po = new StockReservationPO();
        po.setId(reservation.getId());
        po.setTenantId(reservation.getTenantId());
        po.setShopId(reservation.getShopId());
        po.setReservationNo(reservation.getReservationNo());
        po.setOrderNo(reservation.getOrderNo());
        po.setStatus(reservation.getStatus() == null ? null : reservation.getStatus().code());
        po.setExpireAt(reservation.getExpireAt());
        po.setReservedAt(reservation.getReservedAt());
        po.setDeductedAt(reservation.getDeductedAt());
        po.setReleasedAt(reservation.getReleasedAt());
        po.setExpiredAt(reservation.getExpiredAt());
        return po;
    }

    private StockReservation toDomain(StockReservationPO po) {
        return StockReservation.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .reservationNo(po.getReservationNo())
                .orderNo(po.getOrderNo())
                .status(ReservationStatus.fromCode(po.getStatus()))
                .expireAt(po.getExpireAt())
                .reservedAt(po.getReservedAt())
                .deductedAt(po.getDeductedAt())
                .releasedAt(po.getReleasedAt())
                .expiredAt(po.getExpiredAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
