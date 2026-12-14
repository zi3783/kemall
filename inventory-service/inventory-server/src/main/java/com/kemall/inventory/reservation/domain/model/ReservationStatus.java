package com.kemall.inventory.reservation.domain.model;

import com.kemall.inventory.reservation.domain.exception.ReservationBusinessException;
import com.kemall.inventory.reservation.domain.exception.ReservationErrorCode;

/**
 * 预占状态（TCC 三阶段）：
 *
 * <pre>
 * FROZEN(0)：TCC Try 冻结中（reserved_qty 已增加）
 * FROZEN(0)   → RESERVED(1)：TCC Confirm 完成预占，仅迁移状态，不动库存数量
 * FROZEN(0)   → RELEASED(3)：TCC Cancel 解冻，reserved_qty 回减
 * RESERVED(1) → DEDUCTED(2) / RELEASED(3) / EXPIRED(4)
 * </pre>
 *
 * <p>终态（2/3/4）不可再迁移；过期释放任务只处理 RESERVED(1)，
 * FROZEN(0) 由 TC（Seata）驱动终结，fence 框架处理空回滚/悬挂/重试幂等。</p>
 */
public enum ReservationStatus {

    FROZEN(0),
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
        return this != FROZEN && this != RESERVED;
    }

    public boolean isFrozen() {
        return this == FROZEN;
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
