package com.kemall.aftersale.outbox.domain.model;

/**
 * Outbox 消息状态（aftersale_db.outbox_message.status）。
 */
public enum OutboxStatus {

    /** 待发送 */
    PENDING(0),

    /** 发送中（已被某实例抢占，租约到期可被接管） */
    DISPATCHING(1),

    /** 已发送 */
    DISPATCHED(2),

    /** 发送失败待重试 */
    RETRY_PENDING(3),

    /** 死信（超过最大重试次数） */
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
        if (code == null) {
            return PENDING;
        }
        for (OutboxStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return PENDING;
    }
}
