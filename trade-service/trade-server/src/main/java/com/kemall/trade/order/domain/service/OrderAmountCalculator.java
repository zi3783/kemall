package com.kemall.trace.order.domain.service;

import com.kemall.trace.order.domain.model.OrderAmount;
import com.kemall.trace.order.domain.model.TradeOrderItem;

import java.util.List;

/**
 * 订单金额计算规则（纯领域逻辑，无框架/持久化依赖）。
 *
 * <p>规则汇总：</p>
 * <ul>
 *   <li>明细原价小计 = 单价 × 数量；明细应付小计 = 原价小计 - 优惠分摊；</li>
 *   <li>订单原价/优惠/应付 = 明细逐项求和；</li>
 *   <li>订单组金额 = 子订单逐单求和（前提：同币种，跨店铺/跨币种禁止汇总）；</li>
 *   <li>退款合计不可超过实付（不变式由 {@link OrderAmount} 强制）。</li>
 * </ul>
 */
public final class OrderAmountCalculator {

    private OrderAmountCalculator() {
    }

    /**
     * 由明细集合推导订单金额（total/discount/payable 逐项求和，paid/refunded 归零）。
     */
    public static OrderAmount calculateOrderAmount(List<TradeOrderItem> items) {
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("订单明细不能为空");
        }
        long total = 0;
        long discount = 0;
        long payable = 0;
        for (TradeOrderItem item : items) {
            total += item.getOriginalAmount();
            discount += item.getDiscountAmount();
            payable += item.getPayableAmount();
        }
        return OrderAmount.ofParts(total, discount, payable, 0, 0);
    }

    /**
     * 订单组金额汇总：同币种子订单金额逐单求和。
     */
    public static OrderAmount sumOrderAmounts(List<OrderAmount> orderAmounts) {
        if (orderAmounts == null || orderAmounts.isEmpty()) {
            throw new IllegalArgumentException("子订单金额列表不能为空");
        }
        return OrderAmount.sum(orderAmounts);
    }

    /**
     * 全额退款金额：已支付取消场景退剩余实际已支付金额（DDL 实现约束 4：全额退）。
     */
    public static long fullRefundAmount(OrderAmount amount) {
        return amount.paidAmount() - amount.refundedAmount();
    }
}
