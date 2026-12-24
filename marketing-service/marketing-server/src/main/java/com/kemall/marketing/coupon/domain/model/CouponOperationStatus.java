package com.kemall.marketing.coupon.domain.model;

import com.kemall.marketing.common.exception.MarketingBusinessException;
import com.kemall.marketing.common.exception.MarketingErrorCode;

import java.util.Map;

/**
 * 优惠券操作状态（coupon_operation.status）。
 *
 * <pre>
 * 0 PROCESSING 处理中：请求已登记，等待执行完成
 * 1 SUCCESS 成功
 * 2 FAILURE 失败
 * </pre>
 */
public enum CouponOperationStatus {

    /** 处理中 */
    PROCESSING(0),

    /** 成功 */
    SUCCESS(1),

    /** 失败 */
    FAILURE(2),
    ;

    private final int code;

    CouponOperationStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isProcessing() {
        return this == PROCESSING;
    }

    public boolean isSuccess() {
        return this == SUCCESS;
    }

    public boolean isFailure() {
        return this == FAILURE;
    }

    public static CouponOperationStatus fromCode(Integer code) {
        if (code != null) {
            for (CouponOperationStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
        }
        throw new MarketingBusinessException(MarketingErrorCode.COUPON_OPERATION_STATUS_INVALID,
                Map.of("operationStatus", String.valueOf(code)));
    }
}
