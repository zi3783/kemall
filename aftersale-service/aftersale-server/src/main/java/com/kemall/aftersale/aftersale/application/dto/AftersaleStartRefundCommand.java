package com.kemall.aftersale.aftersale.application.dto;

import com.kemall.common.contract.util.Digests;

/**
 * 发起退款编排命令（店铺端 / 审核通过自动钩子共用）。
 *
 * <p>V1 全额口径：按审核通过数量（approvedQty）与金额（approvedAmount）一次发起，
 * 不提供部分退款输入——部分退款通过多轮审核部分通过表达。Trade createRefund
 * 幂等键 = {@code AFTERSALE-REFUND:{aftersaleNo}}（同一售后单仅一笔退款单）。</p>
 */
public record AftersaleStartRefundCommand(long tenantId,
                                          long shopId,
                                          Long operatorId,
                                          String aftersaleNo,
                                          String idempotencyKey) {

    /**
     * 请求规范化哈希（仅售后单号参与：命令无其他输入）。
     */
    public String requestHash() {
        return Digests.sha256Hex(nullSafe(aftersaleNo));
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
