package com.kemall.aftersale.aftersale.application.dto;

import com.kemall.common.contract.util.Digests;

/**
 * 填写退货物流命令（消费者端，包裹 10 待寄出 → 20 运输中）。
 */
public record AftersaleDispatchCommand(long tenantId,
                                       long userId,
                                       long shopId,
                                       String aftersaleNo,
                                       String returnNo,
                                       String carrierCode,
                                       String carrierName,
                                       String trackingNo,
                                       String idempotencyKey) {

    /**
     * 填充 shopId（请求不携带，由售后单定位后回填）。
     */
    public AftersaleDispatchCommand withShopId(long resolvedShopId) {
        return new AftersaleDispatchCommand(tenantId, userId, resolvedShopId, aftersaleNo,
                returnNo, carrierCode, carrierName, trackingNo, idempotencyKey);
    }

    /**
     * 请求规范化哈希：字段固定顺序，保证同参同 hash。
     */
    public String requestHash() {
        return Digests.sha256Hex(nullSafe(aftersaleNo) + '|' + nullSafe(returnNo) + '|'
                + nullSafe(carrierCode) + '|' + nullSafe(carrierName) + '|' + nullSafe(trackingNo) + '|');
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
