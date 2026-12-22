package com.kemall.aftersale.inspection.domain.model;

/**
 * 验收记录状态（aftersale_inspection.status）。
 */
public enum InspectionStatus {

    /** 验收中 */
    INSPECTING(10),

    /** 全部通过 */
    ALL_ACCEPTED(20),

    /** 部分通过 */
    PARTIAL_ACCEPTED(30),

    /** 全部不通过 */
    ALL_REJECTED(40),
    ;

    private final int code;

    InspectionStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isFinished() {
        return this != INSPECTING;
    }

    public static InspectionStatus fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (InspectionStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }
}
