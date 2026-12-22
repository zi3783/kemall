package com.kemall.account.account.domain.model;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;

import java.util.Map;

/**
 * 资金交易状态（account_transaction.status）。
 *
 * <p>V1 采用「事务内一次成功」：资金变动与流水、账本、Outbox 同事务提交，
 * 失败整体回滚，因此成功记录即终态；失败状态保留给人工补偿/审计留痕场景。</p>
 */
public enum TransactionStatus {

    /** 成功 */
    SUCCESS(1),

    /** 失败（仅留痕，不产生余额变动） */
    FAILED(2),
    ;

    private final int code;

    TransactionStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isSuccess() {
        return this == SUCCESS;
    }

    public static TransactionStatus fromCode(Integer code) {
        if (code != null) {
            for (TransactionStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new AccountBusinessException(AccountErrorCode.TRANSACTION_STATUS_INVALID,
                Map.of("transactionStatus", String.valueOf(code)));
    }
}
