package com.kemall.aftersale.audit.domain.model;

/**
 * 审核结论（aftersale_audit_record.audit_result）。
 */
public enum AuditResult {

    /** 通过 */
    APPROVED(1),

    /** 拒绝 */
    REJECTED(2),

    /** 要求补充材料（V1 预留，不改变售后单状态） */
    SUPPLEMENT_REQUIRED(3),
    ;

    private final int code;

    AuditResult(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static AuditResult fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (AuditResult result : values()) {
            if (result.code == code) {
                return result;
            }
        }
        return null;
    }
}
