package com.kemall.fulfill.fulfillment.domain.model;

/**
 * 发货操作类型（shipment_operation.operation_type，与 DDL CHECK 约束一致）。
 */
public enum ShipmentOperationType {

    /** 创建包裹 */
    CREATE_SHIPMENT(1),
    ;

    private final int code;

    ShipmentOperationType(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }
}
