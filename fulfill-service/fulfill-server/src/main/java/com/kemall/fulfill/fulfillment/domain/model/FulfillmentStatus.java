package com.kemall.fulfill.fulfillment.domain.model;

import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillErrorCode;

import java.util.Map;

/**
 * 履约单状态（fulfillment_order.status）。
 *
 * <p>V1 实际推进路径：10 待履约 →（建包裹）20 处理中 → 30 部分发货 → 40 全部发货；
 * 50/60/70 留给后续签收与取消阶段，数值与 DDL CHECK 约束一致。</p>
 */
public enum FulfillmentStatus {

    /** 待履约（订单已支付，尚未建包裹） */
    PENDING(10),

    /** 处理中（已建包裹但未全部交出物流） */
    PROCESSING(20),

    /** 部分发货（部分数量已交给物流） */
    PARTIALLY_SHIPPED(30),

    /** 全部发货 */
    SHIPPED(40),

    /** 部分签收 */
    PARTIALLY_RECEIVED(50),

    /** 已完成（全部签收） */
    COMPLETED(60),

    /** 已取消 */
    CANCELLED(70),
    ;

    private final int code;

    FulfillmentStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static FulfillmentStatus fromCode(Integer code) {
        if (code == null) {
            throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_STATUS_INVALID);
        }
        for (FulfillmentStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_STATUS_INVALID,
                Map.of("code", code));
    }
}
