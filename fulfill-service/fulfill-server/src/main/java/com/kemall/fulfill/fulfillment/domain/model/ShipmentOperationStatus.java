package com.kemall.fulfill.fulfillment.domain.model;

/**
 * 发货操作状态（shipment_operation.status）：1 处理中 2 成功 3 明确失败。
 */
public enum ShipmentOperationStatus {

    PROCESSING(1),

    SUCCESS(2),

    FAILED(3),
    ;

    private final int code;

    ShipmentOperationStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }
}
