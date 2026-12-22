package com.kemall.account.account.domain.model;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;

import java.util.Map;

/**
 * 账户类型（account.account_type）。
 *
 * <p>同一归属主体在同一租户/店铺下，每种类型、每种币种各一个账户
 * （uk_account_owner 唯一键）：余额账户走消费与退款，保证金账户走冻结，
 * 结算账户走商家结算。</p>
 */
public enum AccountType {

    /** 余额账户 */
    BALANCE(1),

    /** 保证金账户 */
    DEPOSIT(2),

    /** 结算账户 */
    SETTLEMENT(3),
    ;

    private final int code;

    AccountType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static AccountType fromCode(Integer code) {
        if (code != null) {
            for (AccountType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new AccountBusinessException(AccountErrorCode.ACCOUNT_TYPE_INVALID,
                Map.of("accountType", String.valueOf(code)));
    }
}
