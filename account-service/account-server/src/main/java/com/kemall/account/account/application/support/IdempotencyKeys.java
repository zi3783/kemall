package com.kemall.account.account.application.support;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;

/**
 * 资金命令幂等键规范。
 *
 * <p>幂等键由调用方通过请求头 {@code Idempotency-Key} 传入，必填且长度 ≤ 128
 * （与 account_operation.idempotency_key 列宽一致）。同一键的作用域由数据库唯一键
 * （tenant, shop, account, operation_type, idempotency_key）限定，跨账户/跨命令类型
 * 互不影响。</p>
 */
public final class IdempotencyKeys {

    /** 幂等键请求头名 */
    public static final String HEADER = "Idempotency-Key";

    /** 幂等键最大长度（与列宽一致） */
    public static final int MAX_LENGTH = 128;

    private IdempotencyKeys() {
    }

    /**
     * 校验并返回规整后的幂等键（去首尾空白）。
     */
    public static String required(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new AccountBusinessException(AccountErrorCode.IDEMPOTENCY_KEY_REQUIRED);
        }
        String key = raw.trim();
        if (key.length() > MAX_LENGTH) {
            throw new AccountBusinessException(AccountErrorCode.IDEMPOTENCY_KEY_INVALID);
        }
        return key;
    }
}
