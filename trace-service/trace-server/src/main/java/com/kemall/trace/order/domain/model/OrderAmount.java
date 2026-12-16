package com.kemall.trace.order.domain.model;

import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;

import java.util.List;
import java.util.Map;

/**
 * 订单金额值对象（单位：分）。
 *
 * <p>对应 trade_order / trade_order_group 的 6 个金额列，不可变。
 * 不变式（与 DDL CHECK 约束及金额计算规则一致）：</p>
 * <ul>
 *   <li>所有金额 &gt;= 0；</li>
 *   <li>{@code payableAmount == totalAmount - discountAmount}（应付 = 原价 - 优惠）；</li>
 *   <li>{@code paidAmount <= payableAmount}（不可超付）；</li>
 *   <li>{@code refundedAmount + refundingAmount <= paidAmount}
 *       （已退 + 退款处理中不可超过实付，对应 DDL CHECK）。</li>
 * </ul>
 */
public record OrderAmount(long totalAmount, long discountAmount, long payableAmount,
                          long paidAmount, long refundedAmount, long refundingAmount) {

    public OrderAmount {
        if (totalAmount < 0 || discountAmount < 0 || payableAmount < 0
                || paidAmount < 0 || refundedAmount < 0 || refundingAmount < 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_AMOUNT_INVALID);
        }
        if (payableAmount != totalAmount - discountAmount) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_AMOUNT_INVALID,
                    Map.of("rule", "payable must equal total - discount"));
        }
        if (paidAmount > payableAmount) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_AMOUNT_INVALID,
                    Map.of("rule", "paid must not exceed payable"));
        }
        if (refundedAmount + refundingAmount > paidAmount) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_AMOUNT_INVALID,
                    Map.of("rule", "refunded + refunding must not exceed paid"));
        }
    }

    /**
     * 全零金额（订单组创建/未计算优惠时的初始态）。
     */
    public static OrderAmount zero() {
        return new OrderAmount(0, 0, 0, 0, 0, 0);
    }

    /**
     * 创建时由原价与优惠推导：payable = total - discount，paid/refunded/refunding 置 0。
     */
    public static OrderAmount ofTotalAndDiscount(long totalAmount, long discountAmount) {
        return new OrderAmount(totalAmount, discountAmount,
                totalAmount - discountAmount, 0, 0, 0);
    }

    /**
     * 五分量重建（退款处理中置 0，兼容旧调用）。
     */
    public static OrderAmount ofParts(long totalAmount, long discountAmount, long payableAmount,
                                      long paidAmount, long refundedAmount) {
        return new OrderAmount(totalAmount, discountAmount, payableAmount,
                paidAmount, refundedAmount, 0);
    }

    /**
     * 全量重建（持久化重建 / 明细汇总覆盖）：六个分量显式给定，不变式照常校验。
     */
    public static OrderAmount ofParts(long totalAmount, long discountAmount, long payableAmount,
                                      long paidAmount, long refundedAmount, long refundingAmount) {
        return new OrderAmount(totalAmount, discountAmount, payableAmount,
                paidAmount, refundedAmount, refundingAmount);
    }

    /**
     * 支付入账：实付增加 delta（不可超付）。
     */
    public OrderAmount applyPayment(long delta) {
        if (delta <= 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_AMOUNT_INVALID,
                    Map.of("rule", "payment delta must be positive"));
        }
        return new OrderAmount(totalAmount, discountAmount, payableAmount,
                paidAmount + delta, refundedAmount, refundingAmount);
    }

    /**
     * 退款入账：退款增加 delta（不可超过实付）。
     */
    public OrderAmount applyRefund(long delta) {
        if (delta <= 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_AMOUNT_INVALID,
                    Map.of("rule", "refund delta must be positive"));
        }
        return new OrderAmount(totalAmount, discountAmount, payableAmount,
                paidAmount, refundedAmount + delta, refundingAmount);
    }

    /**
     * 剩余应付：payable - paid。
     */
    public long remainingPayable() {
        return payableAmount - paidAmount;
    }

    /**
     * 金额维度汇总（同币种前提下由调用方保证币种一致）。
     */
    public static OrderAmount sum(List<OrderAmount> amounts) {
        long total = 0;
        long discount = 0;
        long payable = 0;
        long paid = 0;
        long refunded = 0;
        long refunding = 0;
        for (OrderAmount amount : amounts) {
            total += amount.totalAmount;
            discount += amount.discountAmount;
            payable += amount.payableAmount;
            paid += amount.paidAmount;
            refunded += amount.refundedAmount;
            refunding += amount.refundingAmount;
        }
        return new OrderAmount(total, discount, payable, paid, refunded, refunding);
    }
}
