package com.kemall.trace.ordergroup.domain.service;

import com.kemall.trace.order.domain.model.OrderAmount;
import com.kemall.trace.order.domain.model.OrderStatus;
import com.kemall.trace.order.domain.model.PayStatus;
import com.kemall.trace.ordergroup.domain.model.OrderGroupChildSnapshot;
import com.kemall.trace.ordergroup.domain.model.OrderGroupStatus;

import java.util.List;

/**
 * 订单组状态聚合规则（纯领域逻辑，无框架/持久化依赖）。
 *
 * <p>订单组状态由子订单状态集合推导（同一订单组同币种，金额直接求和）：</p>
 * <ol>
 *   <li>任一子订单处于 80 取消中 → 组 60 取消中；</li>
 *   <li>全部子订单终态：
 *       全为 60 已取消 → 组 70 已取消；
 *       全为 70 已关闭 → 组 50 关闭；
 *       其余混合（含 50 已完成）→ 组 80 部分取消（存在取消成分）或 50 关闭；</li>
 *   <li>存在进行中的子订单：
 *       全部已支付/已完成 → 组 40 已支付；
 *       部分已支付 → 组 30 部分支付；
 *       均未支付 → 组 20 待支付。</li>
 * </ol>
 * <p>支付状态（pay_status）按金额维度推导：退款中/部分退款/已退款优先，
 * 其次按 paid 与 payable 的比较得 未支付/部分支付/已支付。</p>
 */
public final class OrderGroupStatusAggregator {

    private OrderGroupStatusAggregator() {
    }

    /**
     * 聚合结果：组状态 + 组支付状态 + 组金额。
     */
    public record AggregateResult(OrderGroupStatus status, PayStatus payStatus, OrderAmount amount) {
    }

    /**
     * 按子订单快照集合推导订单组状态/支付状态/金额。
     */
    public static AggregateResult aggregate(List<OrderGroupChildSnapshot> children) {
        if (children == null || children.isEmpty()) {
            throw new IllegalArgumentException("子订单快照列表不能为空");
        }

        boolean anyCancelling = false;
        boolean allTerminal = true;
        boolean allCancelled = true;
        boolean allClosed = true;
        boolean anyCancelled = false;
        boolean anyClosed = false;
        boolean anyRefunding = false;
        boolean allPaidish = true;
        boolean anyPaidish = false;

        for (OrderGroupChildSnapshot child : children) {
            OrderStatus status = child.status();
            anyCancelling |= status == OrderStatus.CANCELLING;
            allTerminal &= status.isTerminal();
            allCancelled &= status == OrderStatus.CANCELLED;
            allClosed &= status == OrderStatus.CLOSED;
            anyCancelled |= status == OrderStatus.CANCELLED;
            anyClosed |= status == OrderStatus.CLOSED;
            anyRefunding |= child.payStatus() == PayStatus.REFUNDING;
            boolean paidish = status.isPaidState();
            allPaidish &= paidish;
            anyPaidish |= paidish;
        }

        // 1. 组状态
        OrderGroupStatus groupStatus;
        if (anyCancelling) {
            groupStatus = OrderGroupStatus.CANCELLING;
        } else if (allTerminal) {
            if (allCancelled) {
                groupStatus = OrderGroupStatus.CANCELLED;
            } else if (allClosed) {
                groupStatus = OrderGroupStatus.CLOSED;
            } else {
                groupStatus = anyCancelled ? OrderGroupStatus.PARTIALLY_CANCELLED
                        : OrderGroupStatus.CLOSED;
            }
        } else if (allPaidish) {
            groupStatus = OrderGroupStatus.PAID;
        } else if (anyPaidish) {
            groupStatus = OrderGroupStatus.PARTIALLY_PAID;
        } else {
            groupStatus = OrderGroupStatus.PENDING_PAYMENT;
        }

        // 2. 金额汇总（同币种前提由调用方保证）
        OrderAmount groupAmount = OrderAmount.sum(
                children.stream().map(OrderGroupChildSnapshot::amount).toList());

        // 3. 支付状态推导
        PayStatus groupPayStatus;
        if (anyRefunding) {
            groupPayStatus = PayStatus.REFUNDING;
        } else if (groupAmount.refundedAmount() > 0) {
            groupPayStatus = groupAmount.refundedAmount() == groupAmount.paidAmount()
                    ? PayStatus.REFUNDED
                    : PayStatus.PARTIALLY_REFUNDED;
        } else if (groupAmount.paidAmount() == 0) {
            groupPayStatus = PayStatus.UNPAID;
        } else if (groupAmount.paidAmount() < groupAmount.payableAmount()) {
            groupPayStatus = PayStatus.PARTIALLY_PAID;
        } else {
            groupPayStatus = PayStatus.PAID;
        }

        return new AggregateResult(groupStatus, groupPayStatus, groupAmount);
    }
}
