package com.kemall.trace.ordergroup.domain.service;

import com.kemall.trace.order.domain.model.CancelStatus;
import com.kemall.trace.order.domain.model.OrderStatus;
import com.kemall.trace.ordergroup.domain.exception.OrderGroupBusinessException;
import com.kemall.trace.ordergroup.domain.exception.OrderGroupErrorCode;
import com.kemall.trace.ordergroup.domain.model.OrderGroupChildSnapshot;
import com.kemall.trace.ordergroup.domain.model.TradeOrderGroup;

import java.util.List;
import java.util.Map;

/**
 * 订单组取消资格判断规则（纯领域逻辑，无框架/持久化依赖）。
 *
 * <p>DDL 实现约束 1 的领域表达：组取消采用 all-or-nothing ——
 * 锁定订单组与全部子订单后逐一预检，任一子订单不可取消则整体拒绝，
 * 不允许部分取消的部分提交。</p>
 */
public final class OrderGroupCancelPolicy {

    private OrderGroupCancelPolicy() {
    }

    /**
     * 断言订单组可发起取消：组状态可取消且无进行中的取消申请。
     */
    public static void assertGroupCancellable(TradeOrderGroup group) {
        if (!group.getStatus().isCancellableState()) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_STATUS_INVALID,
                    Map.of("groupNo", String.valueOf(group.getGroupNo()),
                            "status", String.valueOf(group.getStatus())));
        }
        if (!group.getCancelStatus().isRequestable()) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_CANCEL_ALREADY_REQUESTED,
                    Map.of("groupNo", String.valueOf(group.getGroupNo())));
        }
    }

    /**
     * all-or-nothing 预检：任一子订单不可取消则整体拒绝（携带不通过子订单 ID 上下文）。
     *
     * <p>子订单资格判定与单订单策略共享同一状态规则：
     * {@code OrderStatus.isCancellableState()} + {@code CancelStatus.isRequestable()}。</p>
     */
    public static void assertAllChildrenCancellable(List<OrderGroupChildSnapshot> children) {
        if (children == null || children.isEmpty()) {
            throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_CHILDREN_REQUIRED);
        }
        for (OrderGroupChildSnapshot child : children) {
            boolean eligible = child.status().isCancellableState()
                    && !child.status().isTerminal()
                    && child.cancelStatus().isRequestable();
            if (!eligible) {
                throw new OrderGroupBusinessException(OrderGroupErrorCode.GROUP_CANCEL_INELIGIBLE,
                        Map.of("orderId", String.valueOf(child.orderId()),
                                "status", String.valueOf(child.status()),
                                "cancelStatus", String.valueOf(child.cancelStatus())));
            }
        }
    }
}
