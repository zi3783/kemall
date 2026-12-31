package com.kemall.seckill.purchase.domain.model;

/**
 * 限购额度预占结论。
 *
 * @param reserved         是否预占成功
 * @param reservedQuantity 本次预占的数量
 */
public record QuotaReserveResult(boolean reserved, int reservedQuantity) {

    public static QuotaReserveResult reserved(int quantity) {
        return new QuotaReserveResult(true, quantity);
    }

    public static QuotaReserveResult exceeded() {
        return new QuotaReserveResult(false, 0);
    }
}
