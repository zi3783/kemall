package com.kemall.marketing.outbox.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * Outbox 消息状态（outbox_message.status）。
 *
 * <pre>
 * 0 PENDING 待发送：等待 Worker 抢占投递
 * 1 PUBLISHED 已发送：投递成功
 * 2 FAILED 发送失败：超过最大重试次数，转入死信待排查
 * </pre>
 *
 * <p>投递语义：at-least-once，Consumer 必须按 event_id 去重。</p>
 */
public enum OutboxStatus {

    /** 待发送 */
    PENDING(0),

    /** 已发送 */
    PUBLISHED(1),

    /** 发送失败 */
    FAILED(2),
    ;

    private final int code;

    OutboxStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isPending() {
        return this == PENDING;
    }

    public boolean isPublished() {
        return this == PUBLISHED;
    }

    public boolean isFailed() {
        return this == FAILED;
    }

    public static OutboxStatus fromCode(Integer code) {
        if (code != null) {
            for (OutboxStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.OUTBOX_STATUS_INVALID,
                Map.of("outboxStatus", String.valueOf(code)));
    }
}
