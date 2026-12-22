package com.kemall.account.account.domain.model;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;

import java.util.Map;

/**
 * 手工调整方向（account_adjustment.adjustment_type）。
 */
public enum AdjustmentType {

    /** 调增余额（入金） */
    INCREASE(1),

    /** 调减余额（出金） */
    DECREASE(2),
    ;

    private final int code;

    AdjustmentType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    /**
     * 调整对应的资金交易类型：调增走入金，调减走出金。
     */
    public TransactionType transactionType() {
        return this == INCREASE ? TransactionType.CREDIT : TransactionType.DEBIT;
    }

    public static AdjustmentType fromCode(Integer code) {
        if (code != null) {
            for (AdjustmentType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new AccountBusinessException(AccountErrorCode.ADJUSTMENT_TYPE_INVALID,
                Map.of("adjustmentType", String.valueOf(code)));
    }
}
