package com.kemall.account.account.domain.model;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;

import java.util.Map;

/**
 * 账户归属类型（account.owner_type）。
 */
public enum AccountOwnerType {

    /** 消费者用户 */
    USER(1),

    /** 店铺 */
    SHOP(2),

    /** 租户 */
    TENANT(3),

    /** 平台 */
    PLATFORM(4),
    ;

    private final int code;

    AccountOwnerType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static AccountOwnerType fromCode(Integer code) {
        if (code != null) {
            for (AccountOwnerType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
        }
        throw new AccountBusinessException(AccountErrorCode.ACCOUNT_OWNER_TYPE_INVALID,
                Map.of("ownerType", String.valueOf(code)));
    }
}
