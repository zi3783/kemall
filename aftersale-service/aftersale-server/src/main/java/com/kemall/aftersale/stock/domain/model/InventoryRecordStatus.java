package com.kemall.aftersale.stock.domain.model;

/**
 * 售后库存操作记录状态（aftersale_inventory_record.status）。
 */
public enum InventoryRecordStatus {

    /** 待处理 */
    PENDING(0),

    /** 处理中 */
    PROCESSING(1),

    /** 成功 */
    SUCCESS(2),

    /** 失败 */
    FAILED(3),
    ;

    private final int code;

    InventoryRecordStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }

    public static InventoryRecordStatus fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (InventoryRecordStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }
}
