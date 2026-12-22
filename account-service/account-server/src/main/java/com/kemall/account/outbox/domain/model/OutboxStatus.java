package com.kemall.account.outbox.domain.model;

import com.kemall.account.account.domain.exception.AccountBusinessException;
import com.kemall.account.account.domain.exception.AccountErrorCode;

import java.util.Map;

/**
 * Outbox 消息状态（outbox_message.status）。
 *
 * <pre>
 * 0 PENDING   待投递（含重试等待）
 * 1 PUBLISHED 已投递（published_at 非空）
 * 2 FAILED    投递失败（保留 last_error / retry_count，可人工重投）
 * </pre>
 */
public enum OutboxStatus {

    /** 待投递 */
    PENDING(0),

    /** 已投递 */
    PUBLISHED(1),

    /** 投递失败 */
    FAILED(2),
    ;

    private final int code;

    OutboxStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isPublished() {
        return this == PUBLISHED;
    }

    public static OutboxStatus fromCode(Integer code) {
        if (code != null) {
            for (OutboxStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new AccountBusinessException(AccountErrorCode.OUTBOX_STATUS_INVALID,
                Map.of("outboxStatus", String.valueOf(code)));
    }
}
