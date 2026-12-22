package com.kemall.aftersale.aftersale.application.dto;

import com.kemall.common.contract.util.Digests;

import java.util.Comparator;
import java.util.List;

/**
 * 验收登记命令（店铺端）。
 *
 * <p>按包裹登记：每明细 received = accepted + rejected（应用校验 + DB CHECK 双保险），
 * accepted 数量触发 Inventory 退货入库与后续退款。轮次由请求指定，服务端校验为
 * 当前包裹最大轮次 + 1（uk_inspection_round 兜底防并发重复轮次）。</p>
 */
public record AftersaleInspectCommand(long tenantId,
                                      long shopId,
                                      Long operatorId,
                                      String returnNo,
                                      Integer inspectionRound,
                                      String remark,
                                      String idempotencyKey,
                                      List<Item> items) {

    /**
     * 验收明细行（按售后明细 ID 登记；rejectReason 仅 rejected > 0 时有意义）。
     */
    public record Item(long aftersaleItemId,
                       long receivedQty,
                       long acceptedQty,
                       long rejectedQty,
                       String rejectReasonCode,
                       String rejectReason) {
    }

    /**
     * 请求规范化哈希：字段固定顺序 + 明细按 aftersaleItemId 升序，保证同参同 hash。
     */
    public String requestHash() {
        StringBuilder builder = new StringBuilder()
                .append(nullSafe(returnNo)).append('|')
                .append(inspectionRound).append('|')
                .append(nullSafe(remark)).append('|');
        items.stream()
                .filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparingLong(Item::aftersaleItemId))
                .forEach(item -> builder.append(item.aftersaleItemId()).append(':')
                        .append(item.receivedQty()).append(':')
                        .append(item.acceptedQty()).append(':')
                        .append(item.rejectedQty()).append(':')
                        .append(nullSafe(item.rejectReasonCode())).append(':')
                        .append(nullSafe(item.rejectReason())).append(';'));
        return Digests.sha256Hex(builder.toString());
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
