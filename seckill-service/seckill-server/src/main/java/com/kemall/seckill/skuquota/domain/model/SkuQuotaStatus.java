package com.kemall.seckill.skuquota.domain.model;

/**
 * 秒杀商品配额状态。
 */
public enum SkuQuotaStatus {

    PENDING(0, "待启用"),
    ENABLED(1, "启用"),
    DISABLED(2, "停用"),
    ;

    private final int code;

    private final String label;

    SkuQuotaStatus(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public int code() {
        return code;
    }

    public String label() {
        return label;
    }

    public static SkuQuotaStatus of(Integer code) {
        if (code == null) {
            return PENDING;
        }
        for (SkuQuotaStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return PENDING;
    }
}
