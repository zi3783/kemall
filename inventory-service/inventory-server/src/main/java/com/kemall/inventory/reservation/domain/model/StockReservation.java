package com.kemall.inventory.reservation.domain.model;

import com.kemall.inventory.reservation.domain.exception.ReservationBusinessException;
import com.kemall.inventory.reservation.domain.exception.ReservationErrorCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 订单库存预占聚合根。
 *
 * <p>{@code shopId} 为下单店铺（&gt;0），预占只能由店铺发起；
 * 状态机：RESERVED(1) → DEDUCTED(2) / RELEASED(3) / EXPIRED(4)，终态不可再迁移。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockReservation {

    private Long id;

    private Long tenantId;

    /** 下单店铺（>0） */
    private Long shopId;

    private String reservationNo;

    private String orderNo;

    private ReservationStatus status;

    private LocalDateTime expireAt;

    private LocalDateTime reservedAt;

    private LocalDateTime deductedAt;

    private LocalDateTime releasedAt;

    private LocalDateTime expiredAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 扣减：仅 RESERVED 状态可迁移。
     */
    public void deduct() {
        assertReserved();
        this.status = ReservationStatus.DEDUCTED;
        this.deductedAt = LocalDateTime.now();
    }

    /**
     * 释放：仅 RESERVED 状态可迁移。
     */
    public void release() {
        assertReserved();
        this.status = ReservationStatus.RELEASED;
        this.releasedAt = LocalDateTime.now();
    }

    /**
     * 过期释放：仅 RESERVED 状态可迁移。
     */
    public void expire() {
        assertReserved();
        this.status = ReservationStatus.EXPIRED;
        this.expiredAt = LocalDateTime.now();
    }

    private void assertReserved() {
        if (status == null || status.isTerminal()) {
            throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_STATUS_INVALID);
        }
    }
}
