package com.kemall.trace.order.domain.service;

import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;
import com.kemall.trace.order.domain.model.TradeOrder;

import java.util.Map;

/**
 * 订单取消资格判断规则（纯领域逻辑，无框架/持久化依赖）。
 *
 * <p>资格规则：</p>
 * <ul>
 *   <li>状态处于可取消区间：10 待库存 / 20 待支付 / 30 已支付 / 40 履约中；</li>
 *   <li>取消状态允许新申请：0 无 / 4 异常待恢复（重新推进）；已申请/处理中拒绝；</li>
 *   <li>取消路径由状态决定：
 *       未支付（10/20）→ 关闭并释放库存预占；
 *       已支付（30/40）→ 退款（全额退剩余实付）+ 独立库存补偿入库，
 *       禁止对已扣减（DEDUCTED）的预占执行 RELEASE（DDL 实现约束 4）。</li>
 * </ul>
 *
 * <p>订单组级 all-or-nothing 预检由 ordergroup 子域的
 * {@code OrderGroupCancelPolicy} 基于 {@code OrderStatus.isCancellableState()} 等
 * 枚举规则完成，与本策略共享同一套状态判定。</p>
 */
public final class CancelEligibilityPolicy {

    private CancelEligibilityPolicy() {
    }

    /**
     * 取消路径。
     */
    public enum CancelPath {

        /** 未支付：关闭支付单 + 释放库存预占 */
        UNPAID_RELEASE,

        /** 已支付：全额退款 + 独立库存补偿入库 */
        PAID_REFUND,
    }

    /**
     * 断言订单可取消，不可取消抛 45013/45014（带订单号上下文）。
     */
    public static void assertCancellable(TradeOrder order) {
        if (!order.getStatus().isCancellableState()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_CANCEL_INELIGIBLE,
                    Map.of("orderNo", String.valueOf(order.getOrderNo()),
                            "status", String.valueOf(order.getStatus())));
        }
        if (!order.getCancelStatus().isRequestable()) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_CANCEL_ALREADY_REQUESTED,
                    Map.of("orderNo", String.valueOf(order.getOrderNo()),
                            "cancelStatus", String.valueOf(order.getCancelStatus())));
        }
    }

    /**
     * 解析取消路径：未支付释放库存 / 已支付退款补偿。
     */
    public static CancelPath resolveCancelPath(TradeOrder order) {
        assertCancellable(order);
        return order.getStatus().isPaidState() ? CancelPath.PAID_REFUND : CancelPath.UNPAID_RELEASE;
    }
}
