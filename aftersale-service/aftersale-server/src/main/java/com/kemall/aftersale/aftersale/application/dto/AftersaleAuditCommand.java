package com.kemall.aftersale.aftersale.application.dto;

import com.kemall.common.contract.util.Digests;

import java.util.Comparator;
import java.util.List;

/**
 * 售后审核命令（店铺端）。
 *
 * <p>多轮审核：每轮可部分通过明细行（累计通过 ≤ 申请），全部通过时整单迁移审核通过；
 * 或整体拒绝（终态，释放 Trade 占用）。轮次由请求指定，服务端校验为当前最大轮次 + 1。</p>
 */
public record AftersaleAuditCommand(long tenantId,
                                    long shopId,
                                    Long operatorId,
                                    String aftersaleNo,
                                    Integer auditRound,
                                    Integer result,
                                    String rejectReason,
                                    String auditRemark,
                                    String idempotencyKey,
                                    List<Item> items) {

    /**
     * 审核通过明细行（按售后明细 ID 指定通过数量/金额，金额可空按比例分摊）。
     */
    public record Item(long aftersaleItemId, long approvedQty, Long approvedAmount) {
    }

    /**
     * 请求规范化哈希：字段固定顺序 + 明细按 aftersaleItemId 升序，保证同参同 hash。
     */
    public String requestHash() {
        StringBuilder builder = new StringBuilder()
                .append(nullSafe(aftersaleNo)).append('|')
                .append(auditRound).append('|')
                .append(result).append('|')
                .append(nullSafe(rejectReason)).append('|')
                .append(nullSafe(auditRemark)).append('|');
        items.stream()
                .filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparingLong(Item::aftersaleItemId))
                .forEach(item -> builder.append(item.aftersaleItemId()).append(':')
                        .append(item.approvedQty()).append(':')
                        .append(item.approvedAmount() == null ? "" : item.approvedAmount()).append(';'));
        return Digests.sha256Hex(builder.toString());
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
