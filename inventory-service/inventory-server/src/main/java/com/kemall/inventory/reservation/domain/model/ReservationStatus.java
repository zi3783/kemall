package com.kemall.inventory.reservation.domain.model;

import com.kemall.inventory.reservation.domain.exception.ReservationBusinessException;
import com.kemall.inventory.reservation.domain.exception.ReservationErrorCode;

/**
 * 预占状态：RESERVED(1) → DEDUCTED(2) / RELEASED(3) / EXPIRED(4)。
 *
 * <p>终态（2/3/4）不可再迁移。</p>
 */
public enum ReservationStatus {

    RESERVED(1),
    DEDUCTED(2),
    RELEASED(3),
    EXPIRED(4),
    ;

    private final int code;

    ReservationStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isTerminal() {
        return this != RESERVED;
    }

    public static ReservationStatus fromCode(Integer code) {
        if (code == null) {
            throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_STATUS_INVALID);
        }
        for (ReservationStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new ReservationBusinessException(ReservationErrorCode.RESERVATION_STATUS_INVALID);
    }
}
