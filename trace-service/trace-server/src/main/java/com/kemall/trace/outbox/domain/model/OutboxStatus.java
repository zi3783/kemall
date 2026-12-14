package com.kemall.trace.outbox.domain.model;

/**
 * Outbox 消息状态（outbox_message.status）。
 */
public enum OutboxStatus {

    /** 待投递 */
    PENDING(0),

    /** 投递中（已被扫描器抢占，locked_until 防止并发重复投递） */
    DISPATCHING(1),

    /** 已投递 */
    DISPATCHED(2),

    /** 待重试（投递失败，next_retry_at 退避） */
    RETRY_PENDING(3),

    /** 死信（超过最大重试次数，需人工处理） */
    DEAD(4),
    ;

    private final int code;

    OutboxStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static OutboxStatus fromCode(Integer code) {
        for (OutboxStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new IllegalArgumentException("未知 outbox 状态: " + code);
    }
}
