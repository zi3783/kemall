package com.kemall.aftersale.aftersale.application.dto;

import com.kemall.common.contract.util.Digests;

import java.util.Comparator;
import java.util.List;

/**
 * 申请售后命令（消费者端）。
 *
 * <p>skuId 等商品信息不由请求提供，统一以 Trade 快照为准；请求只携带
 * 订单号与按 {@code orderItemId} 指定的申请数量。</p>
 */
public record AftersaleApplyCommand(long tenantId,
                                    long userId,
                                    long shopId,
                                    String orderNo,
                                    Integer type,
                                    String reasonCode,
                                    String reasonDesc,
                                    String idempotencyKey,
                                    List<Item> items) {

    /**
     * 申请明细行（按 Trade 订单商品明细 ID 指定数量）。
     */
    public record Item(long orderItemId, long quantity) {
    }

    /**
     * 请求规范化哈希：字段固定顺序 + 明细按 orderItemId 升序，保证同参同 hash。
     */
    public String requestHash() {
        StringBuilder builder = new StringBuilder()
                .append(nullSafe(orderNo)).append('|')
                .append(shopId).append('|')
                .append(type).append('|')
                .append(nullSafe(reasonCode)).append('|')
                .append(nullSafe(reasonDesc)).append('|');
        items.stream()
                .sorted(Comparator.comparingLong(Item::orderItemId))
                .forEach(item -> builder.append(item.orderItemId()).append(':')
                        .append(item.quantity()).append(';'));
        return Digests.sha256Hex(builder.toString());
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
