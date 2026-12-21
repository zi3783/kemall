package com.kemall.fulfill.fulfillment.domain.model;

/**
 * 发货操作类型（shipment_operation.operation_type，与 DDL CHECK 约束一致）。
 */
public enum ShipmentOperationType {

    /** 创建包裹 */
    CREATE_SHIPMENT(1),

    /** 确认发货（20 待发货 → 30 已发货，计入已发数量） */
    CONFIRM_DISPATCH(2),

    /** 确认签收（店铺手工签收） */
    CONFIRM_RECEIVE(4),
    ;

    private final int code;

    ShipmentOperationType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }
}
