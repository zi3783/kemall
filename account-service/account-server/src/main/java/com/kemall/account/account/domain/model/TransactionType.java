package com.kemall.account.account.domain.model;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;

import java.util.Map;

/**
 * 资金交易类型（account_transaction.transaction_type，与 account_operation.operation_type 同一套编码）。
 *
 * <pre>
 * 1 CREDIT         入金：可用 +amount
 * 2 DEBIT          出金：可用 -amount
 * 3 FREEZE         冻结：可用 -amount，冻结 +amount
 * 4 CAPTURE_FROZEN 冻结扣减（核销）：冻结 -amount（可用不变）
 * 5 RELEASE_FROZEN 冻结解冻：冻结 -amount，可用 +amount
 * 6 REFUND_CREDIT  退款入账：可用 +amount
 * 7 ADJUSTMENT     手工调整：按调整方向入金/出金
 * </pre>
 *
 * <p>终态冻结记录不可复用：冻结一经核销或解冻即关闭，禁止重复扣减/解冻。</p>
 */
public enum TransactionType {

    /** 入金 */
    CREDIT(1),

    /** 出金 */
    DEBIT(2),

    /** 冻结 */
    FREEZE(3),

    /** 冻结扣减（核销冻结） */
    CAPTURE_FROZEN(4),

    /** 冻结解冻 */
    RELEASE_FROZEN(5),

    /** 退款入账 */
    REFUND_CREDIT(6),

    /** 手工调整 */
    ADJUSTMENT(7),
    ;

    private final int code;

    TransactionType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isFreeze() {
        return this == FREEZE;
    }

    public boolean isCapture() {
        return this == CAPTURE_FROZEN;
    }

    public boolean isRelease() {
        return this == RELEASE_FROZEN;
    }

    /**
     * 是否影响「可用余额」（冻结/解冻会同时影响两者，入金/出金/退款/调整影响可用）。
     */
    public boolean affectsAvailable() {
        return this != CAPTURE_FROZEN;
    }

    /**
     * 是否影响「冻结余额」（冻结/解冻/核销三类）。
     */
    public boolean affectsFrozen() {
        return this == FREEZE || this == CAPTURE_FROZEN || this == RELEASE_FROZEN;
    }

    public static TransactionType fromCode(Integer code) {
        if (code != null) {
            for (TransactionType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new AccountBusinessException(AccountErrorCode.TRANSACTION_TYPE_INVALID,
                Map.of("transactionType", String.valueOf(code)));
    }
}
