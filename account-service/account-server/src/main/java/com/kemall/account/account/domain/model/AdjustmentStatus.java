package com.kemall.account.account.domain.model;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;

import java.util.Map;
import java.util.Set;

/**
 * 手工调整单状态（account_adjustment.status）。
 *
 * <pre>
 * 0 PENDING   待审批 → 1 通过 / 2 拒绝 / 4 取消
 * 1 APPROVED  已通过 → 3 已执行（产生资金交易）
 * 2 REJECTED  已拒绝（终态）
 * 3 EXECUTED  已执行（终态）
 * 4 CANCELLED 已取消（终态）
 * </pre>
 *
 * <p>申请人与审批人必须为不同人（DB CHECK + 应用双重保证）。</p>
 */
public enum AdjustmentStatus {

    /** 待审批 */
    PENDING(0),

    /** 已通过（待执行） */
    APPROVED(1),

    /** 已拒绝 */
    REJECTED(2),

    /** 已执行 */
    EXECUTED(3),

    /** 已取消 */
    CANCELLED(4),
    ;

    private final int code;

    AdjustmentStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isPending() {
        return this == PENDING;
    }

    public boolean isTerminal() {
        return this == REJECTED || this == EXECUTED || this == CANCELLED;
    }

    /**
     * 状态机迁移校验（非法迁移直接抛业务异常）。
     */
    public void assertCanTransitionTo(AdjustmentStatus target) {
        if (!ALLOWED_TRANSITIONS.getOrDefault(this, Set.of()).contains(target)) {
            throw new AccountBusinessException(AccountErrorCode.ADJUSTMENT_STATUS_INVALID,
                    Map.of("from", String.valueOf(this.code), "to", String.valueOf(target.code)));
        }
    }

    private static final Map<AdjustmentStatus, Set<AdjustmentStatus>> ALLOWED_TRANSITIONS = Map.of(
            PENDING, Set.of(APPROVED, REJECTED, CANCELLED),
            APPROVED, Set.of(EXECUTED)
    );

    public static AdjustmentStatus fromCode(Integer code) {
        if (code != null) {
            for (AdjustmentStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new AccountBusinessException(AccountErrorCode.ADJUSTMENT_STATUS_INVALID,
                Map.of("adjustmentStatus", String.valueOf(code)));
    }
}
