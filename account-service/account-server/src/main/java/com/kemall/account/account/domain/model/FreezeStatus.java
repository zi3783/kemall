package com.kemall.account.account.domain.model;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;

import java.util.Map;

/**
 * 冻结状态（account_freeze.status）。
 *
 * <pre>
 * 1 FROZEN   冻结中：可核销（全额）或解冻（全额）
 * 2 CAPTURED 已核销：终态，资金已实际扣除
 * 3 RELEASED 已解冻：终态，冻结资金已回到可用余额
 * </pre>
 *
 * <p>V1 仅支持全额核销或全额解冻，终态冻结记录不可复用。</p>
 */
public enum FreezeStatus {

    /** 冻结中 */
    FROZEN(1),

    /** 已核销（终态） */
    CAPTURED(2),

    /** 已解冻（终态） */
    RELEASED(3),
    ;

    private final int code;

    FreezeStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isFrozen() {
        return this == FROZEN;
    }

    /**
     * 是否终态：终态后不可再次核销/解冻。
     */
    public boolean isTerminal() {
        return this == CAPTURED || this == RELEASED;
    }

    public static FreezeStatus fromCode(Integer code) {
        if (code != null) {
            for (FreezeStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new AccountBusinessException(AccountErrorCode.FREEZE_STATUS_INVALID,
                Map.of("freezeStatus", String.valueOf(code)));
    }
}
