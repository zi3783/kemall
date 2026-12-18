package com.kemall.trade.order.domain.service;

import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.model.TradeOrderItem;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 退款金额分摊规则（纯领域逻辑，无框架/持久化依赖）。
 *
 * <p>按 SKU 退款：每个明细独立计算，互不共享尾差。</p>
 * <ul>
 *   <li>行退款额 = {@code payableAmount * 退款数量 / 购买数量} 向下取整；</li>
 *   <li>数量校验：{@code 0 < 退款数量 <= 购买数量 - 已退数量}；</li>
 *   <li>同一次退款内 SKU 不允许重复；</li>
 *   <li>全额退款（取消路径）以「实付 - 已退」为目标金额，尾差并入最后一行，
 *       保证退款完成后 {@code refunded == paid}。</li>
 * </ul>
 */
public final class RefundAmountCalculator {

    private RefundAmountCalculator() {
    }

    /**
     * 退款申请行（SKU + 数量）。
     */
    public record LineRequest(Long skuId, long quantity) {
    }

    /**
     * 退款分摊结果行。
     */
    public record LineResult(Long skuId, long quantity, long amount) {
    }

    /**
     * 部分退款：按明细应付比例计算，合计不得超过剩余可退金额。
     *
     * @param remainingRefundable 剩余可退金额（实付 - 已退）
     */
    public static List<LineResult> allocatePartial(List<TradeOrderItem> items,
                                                   List<LineRequest> lines,
                                                   long remainingRefundable) {
        if (lines == null || lines.isEmpty()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_QUANTITY_INVALID);
        }
        assertNoDuplicateSku(lines);
        Map<Long, TradeOrderItem> itemBySku = indexBySku(items);
        List<LineResult> results = new ArrayList<>(lines.size());
        long total = 0;
        for (LineRequest line : lines) {
            TradeOrderItem item = itemBySku.get(line.skuId());
            if (item == null) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_QUANTITY_INVALID,
                        Map.of("skuId", String.valueOf(line.skuId()), "rule", "sku not in order"));
            }
            long refundable = item.getQuantity() - item.getRefundedQuantity();
            if (line.quantity() <= 0 || line.quantity() > refundable) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_QUANTITY_INVALID,
                        Map.of("skuId", String.valueOf(line.skuId()),
                                "requested", line.quantity(), "refundable", refundable));
            }
            long amount = item.getPayableAmount() * line.quantity() / item.getQuantity();
            total += amount;
            results.add(new LineResult(line.skuId(), line.quantity(), amount));
        }
        if (total <= 0 || total > remainingRefundable) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_AMOUNT_EXCEEDED,
                    Map.of("requested", total, "remainingRefundable", remainingRefundable));
        }
        return results;
    }

    /**
     * 全额退款（取消路径）：全部剩余数量，金额以「实付 - 已退」为目标，
     * 尾差并入最后一行，保证退款后 {@code refunded == paid}。
     */
    public static List<LineResult> allocateRemaining(List<TradeOrderItem> items, long targetRefund) {
        if (items == null || items.isEmpty()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_QUANTITY_INVALID);
        }
        if (targetRefund <= 0) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_AMOUNT_EXCEEDED,
                    Map.of("targetRefund", targetRefund));
        }
        List<LineResult> results = new ArrayList<>();
        long accumulated = 0;
        for (TradeOrderItem item : items) {
            long remainingQty = item.getQuantity() - item.getRefundedQuantity();
            if (remainingQty <= 0) {
                continue;
            }
            long remainingAmount = item.getPayableAmount() - item.getRefundedAmount();
            accumulated += remainingAmount;
            results.add(new LineResult(item.getSkuId(), remainingQty, remainingAmount));
        }
        if (results.isEmpty()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_QUANTITY_INVALID,
                    Map.of("rule", "nothing left to refund"));
        }
        // 实付与应付在正常支付链路上相等；若存在差额，尾差并入最后一行以保证金额闭环
        long delta = targetRefund - accumulated;
        if (delta != 0) {
            LineResult last = results.get(results.size() - 1);
            long adjusted = last.amount() + delta;
            if (adjusted < 0) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_AMOUNT_EXCEEDED,
                        Map.of("targetRefund", targetRefund, "allocated", accumulated));
            }
            results.set(results.size() - 1, new LineResult(last.skuId(), last.quantity(), adjusted));
        }
        return results;
    }

    /**
     * 汇总退款总额。
     */
    public static long totalAmount(List<LineResult> lines) {
        long total = 0;
        for (LineResult line : lines) {
            total += line.amount();
        }
        return total;
    }

    private static void assertNoDuplicateSku(List<LineRequest> lines) {
        Set<Long> seen = new HashSet<>();
        for (LineRequest line : lines) {
            if (!seen.add(line.skuId())) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_REFUND_QUANTITY_INVALID,
                        Map.of("skuId", String.valueOf(line.skuId()), "rule", "duplicate sku in refund"));
            }
        }
    }

    private static Map<Long, TradeOrderItem> indexBySku(List<TradeOrderItem> items) {
        Map<Long, TradeOrderItem> map = new LinkedHashMap<>();
        if (items != null) {
            for (TradeOrderItem item : items) {
                map.put(item.getSkuId(), item);
            }
        }
        return map;
    }
}
