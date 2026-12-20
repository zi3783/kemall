package com.kemall.fulfill.fulfillment.domain.model;

import com.kemall.fulfill.fulfillment.domain.exception.FulfillBusinessException;
import com.kemall.fulfill.fulfillment.domain.exception.FulfillErrorCode;

import java.util.Map;

/**
 * 包裹状态（shipment.status）。
 *
 * <p>V1 只写 20 待发货（未提供运单号）与 30 已发货（提供运单号）；
 * 40~80 留给后续物流轨迹与签收阶段，数值与 DDL CHECK 约束一致。</p>
 */
public enum ShipmentStatus {

    /** 已创建 */
    CREATED(10),

    /** 待发货（包裹已建，尚无运单号） */
    PENDING_SHIP(20),

    /** 已发货（已交给物流） */
    SHIPPED(30),

    /** 运输中 */
    IN_TRANSIT(40),

    /** 派送中 */
    DELIVERING(50),

    /** 已签收 */
    RECEIVED(60),

    /** 物流异常 */
    EXCEPTION(70),

    /** 已取消 */
    CANCELLED(80),
    ;

    private final int code;

    ShipmentStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static ShipmentStatus fromCode(Integer code) {
        if (code == null) {
            throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_STATUS_INVALID);
        }
        for (ShipmentStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new FulfillBusinessException(FulfillErrorCode.FULFILLMENT_STATUS_INVALID,
                Map.of("code", code));
    }
}
