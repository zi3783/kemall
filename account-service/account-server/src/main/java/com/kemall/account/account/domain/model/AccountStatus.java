package com.kemall.account.account.domain.model;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;

import java.util.Map;

/**
 * 账户状态（account.status）。
 *
 * <pre>
 * 1 ACTIVE 正常：可充值、扣款、冻结、退款入账
 * 2 FROZEN 冻结：禁止出金（扣款/冻结），允许入金（充值/退款）
 * 3 CLOSED 已关闭：终态，禁止一切资金变动
 * </pre>
 */
public enum AccountStatus {

    /** 正常 */
    ACTIVE(1),

    /** 冻结 */
    FROZEN(2),

    /** 已关闭（终态） */
    CLOSED(3),
    ;

    private final int code;

    AccountStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isActive() {
        return this == ACTIVE;
    }

    public boolean isClosed() {
        return this == CLOSED;
    }

    /**
     * 是否允许资金出金（扣款 / 冻结）：仅正常账户允许。
     */
    public boolean allowsDebit() {
        return this == ACTIVE;
    }

    /**
     * 是否允许资金入金（充值 / 退款）：冻结账户仍允许入金，关闭账户不允许。
     */
    public boolean allowsCredit() {
        return this != CLOSED;
    }

    public static AccountStatus fromCode(Integer code) {
        if (code != null) {
            for (AccountStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new AccountBusinessException(AccountErrorCode.ACCOUNT_STATUS_INVALID,
                Map.of("status", String.valueOf(code)));
    }
}
