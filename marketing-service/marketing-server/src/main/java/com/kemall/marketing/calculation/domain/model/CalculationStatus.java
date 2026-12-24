package com.kemall.marketing.calculation.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 营销计算状态（promotion_calculation.calculation_status）。
 *
 * <pre>
 * 0 PREVIEW 试算：临时计算结果，可过期失效
 * 1 RESERVED 已锁定：下单时锁定计算结果，等待确认
 * 2 CONFIRMED 已确认：订单确认后计算结果生效
 * 3 INVALIDATED 已失效：试算/锁定结果过期或订单取消
 * </pre>
 */
public enum CalculationStatus {

    /** 试算 */
    PREVIEW(0),

    /** 已锁定 */
    RESERVED(1),

    /** 已确认 */
    CONFIRMED(2),

    /** 已失效 */
    INVALIDATED(3),
    ;

    private final int code;

    CalculationStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isPreview() {
        return this == PREVIEW;
    }

    public boolean isReserved() {
        return this == RESERVED;
    }

    public boolean isConfirmed() {
        return this == CONFIRMED;
    }

    public boolean isInvalidated() {
        return this == INVALIDATED;
    }

    public static CalculationStatus fromCode(Integer code) {
        if (code != null) {
            for (CalculationStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.CALCULATION_STATUS_INVALID,
                Map.of("calculationStatus", String.valueOf(code)));
    }
}
