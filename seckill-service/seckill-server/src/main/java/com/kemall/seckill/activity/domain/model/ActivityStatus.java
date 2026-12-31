package com.kemall.seckill.activity.domain.model;

/**
 * 秒杀活动状态。
 */
public enum ActivityStatus {

    DRAFT(0, "草稿"),
    PENDING(1, "待开始"),
    ACTIVE(2, "进行中"),
    ENDED(3, "已结束"),
    CANCELED(4, "已取消"),
    ;

    private final int code;

    private final String label;

    ActivityStatus(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public int code() {
        return code;
    }

    public String label() {
        return label;
    }

    public static ActivityStatus of(Integer code) {
        if (code == null) {
            return DRAFT;
        }
        for (ActivityStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return DRAFT;
    }
}
