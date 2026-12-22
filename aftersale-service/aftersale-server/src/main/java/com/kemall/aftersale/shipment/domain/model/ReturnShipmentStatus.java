package com.kemall.aftersale.shipment.domain.model;

/**
 * 退货包裹状态（aftersale_return_shipment.status）。
 *
 * <pre>
 * 10 待寄出（消费者已申请退货）→ 20 运输中（填写物流单号）
 * 20 运输中 → 30 已签收（物流回调） / 40 物流异常（回调）
 * 10/20 → 50 已取消（售后单取消联动）
 * 30 已签收：等待商家验收（签收≠验收）
 * </pre>
 */
public enum ReturnShipmentStatus {

    /** 待寄出 */
    WAIT_SHIP(10),

    /** 运输中 */
    SHIPPING(20),

    /** 已签收 */
    SIGNED(30),

    /** 物流异常 */
    ABNORMAL(40),

    /** 已取消 */
    CANCELLED(50),
    ;

    private final int code;

    ReturnShipmentStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public boolean isTerminal() {
        return this == SIGNED || this == CANCELLED;
    }

    public static ReturnShipmentStatus fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (ReturnShipmentStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }
}
