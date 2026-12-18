package com.kemall.trace.order.application.service;

import com.kemall.inventory.api.rpc.dto.ReservationRpcInfo;
import com.kemall.inventory.api.rpc.dto.ReserveOrderLineRpc;
import com.kemall.trace.order.application.dto.OrderDraft;
import com.kemall.trace.order.application.tcc.OrderCreateTccAction;
import com.kemall.trace.order.domain.gateway.InventoryReservationTccGateway;
import com.kemall.trace.order.domain.model.TradeOrder;
import lombok.RequiredArgsConstructor;
import org.apache.seata.spring.annotation.GlobalTransactional;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 下单全局事务执行器（TM 入口，独立 Bean 避免自调用导致 @GlobalTransactional 失效）。
 *
 * <p>Try 顺序（满足"生成订单之前预扣库存"）：
 * ① 逐店铺 RPC 冻结库存（shopId 升序，all-or-nothing）→ ② 本地 TCC Try 落库。
 * 任一失败 → TC 驱动所有分支 Cancel（库存解冻、订单置 60 已取消）；
 * 全部成功 → TC 驱动 Confirm（库存完成预占、订单 20 待支付 + 超时事件）。</p>
 *
 * <p>约束：不跨 RPC 持有本地 DB 事务（DDL 约束 2）——本地事务仅存在于
 * OrderCreateTccActionImpl.tryCreate 内部；全局一致性由 Seata 保证。</p>
 */
@Component
@RequiredArgsConstructor
public class GlobalOrderCreateExecutor {

    private final InventoryReservationTccGateway inventoryReservationTccGateway;

    private final OrderCreateTccAction orderCreateTccAction;

    @GlobalTransactional(rollbackFor = Exception.class)
    public OrderDraft execute(OrderDraft draft) {
        for (TradeOrder order : draft.getOrders()) {
            List<ReserveOrderLineRpc> lines = order.getItems().stream()
                    .map(item -> {
                        ReserveOrderLineRpc line = new ReserveOrderLineRpc();
                        line.setOrderLineNo(String.valueOf(item.getSkuId()));
                        line.setSkuId(item.getSkuId());
                        line.setQuantity(item.getQuantity());
                        return line;
                    })
                    .toList();
            ReservationRpcInfo reservation = inventoryReservationTccGateway.tryFreeze(
                    draft.getTenantId(), order.getShopId(), order.getOrderNo(),
                    order.getOrderNo(), lines, order.getPaymentDeadline());
            // 预占引用写入草稿（不落状态，状态迁移由 Confirm 完成）
            order.setReservationId(reservation.getId());
        }
        List<String> orderNos = draft.getOrders().stream().map(TradeOrder::getOrderNo).toList();
        orderCreateTccAction.tryCreate(null, draft.getTenantId(), orderNos,
                draft.getGroup() == null ? null : draft.getGroup().getGroupNo(),
                draft.getIdempotencyKey(), draft);
        return draft;
    }
}
