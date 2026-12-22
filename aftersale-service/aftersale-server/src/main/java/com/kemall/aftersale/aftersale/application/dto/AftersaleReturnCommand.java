package com.kemall.aftersale.aftersale.application.dto;

import com.kemall.common.contract.util.Digests;

import java.util.Comparator;
import java.util.List;

/**
 * 创建退货包裹命令（消费者端）。
 *
 * <p>物流信息可同时提供（建单即寄出，包裹 20 运输中 + 主单 40→50），
 * 也可稍后通过填物流接口提供（包裹 10 待寄出）。跨包裹累计寄回数量
 * 不得超过审核通过数量，由 aftersale_item 行锁下校验。</p>
 */
public record AftersaleReturnCommand(long tenantId,
                                     long userId,
                                     long shopId,
                                     String aftersaleNo,
                                     String senderName,
                                     String senderPhone,
                                     String carrierCode,
                                     String carrierName,
                                     String trackingNo,
                                     String idempotencyKey,
                                     List<Item> items) {

    /**
     * 本包裹寄回明细行（按售后商品明细 ID 指定数量）。
     */
    public record Item(long aftersaleItemId, long returnQty) {
    }

    /**
     * 是否同时填写物流（建单即寄出）。
     */
    public boolean withTracking() {
        return carrierCode != null && !carrierCode.isBlank()
                && trackingNo != null && !trackingNo.isBlank();
    }

    /**
     * 填充 shopId（请求不携带，由售后单定位后回填）。
     */
    public AftersaleReturnCommand withShopId(long resolvedShopId) {
        return new AftersaleReturnCommand(tenantId, userId, resolvedShopId, aftersaleNo,
                senderName, senderPhone, carrierCode, carrierName, trackingNo, idempotencyKey, items);
    }

    /**
     * 请求规范化哈希：字段固定顺序 + 明细按 aftersaleItemId 升序，保证同参同 hash。
     */
    public String requestHash() {
        StringBuilder builder = new StringBuilder()
                .append(nullSafe(aftersaleNo)).append('|')
                .append(nullSafe(senderName)).append('|')
                .append(nullSafe(senderPhone)).append('|')
                .append(nullSafe(carrierCode)).append('|')
                .append(nullSafe(carrierName)).append('|')
                .append(nullSafe(trackingNo)).append('|');
        items.stream()
                .sorted(Comparator.comparingLong(Item::aftersaleItemId))
                .forEach(item -> builder.append(item.aftersaleItemId()).append(':')
                        .append(item.returnQty()).append(';'));
        return Digests.sha256Hex(builder.toString());
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
