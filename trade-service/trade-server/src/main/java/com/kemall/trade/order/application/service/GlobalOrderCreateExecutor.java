package com.kemall.trade.order.application.service;

import com.kemall.inventory.api.rpc.dto.ReservationRpcInfo;
import com.kemall.inventory.api.rpc.dto.ReserveOrderLineRpc;
import com.kemall.trade.order.application.dto.OrderDraft;
import com.kemall.trade.order.application.tcc.OrderCreateTccAction;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.gateway.InventoryReservationTccGateway;
import com.kemall.trade.order.domain.gateway.MarketingBenefitTccGateway;
import com.kemall.trade.order.domain.model.TradeOrder;
import lombok.RequiredArgsConstructor;
import org.apache.seata.spring.annotation.GlobalTransactional;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 下单全局事务执行器（TM 入口，独立 Bean 避免自调用导致 @GlobalTransactional 失效）。
 *
 * <p>Try 顺序（满足"生成订单之前预扣库存"）：
 * ① 营销权益锁定（结算试算快照，仅当存在优惠）→ ② 逐店铺 RPC 冻结库存（shopId 升序，all-or-nothing）
 * → ③ 本地 TCC Try 落库。
 * 任一失败 → TC 驱动所有分支 Cancel（优惠券解锁、库存解冻、订单置 60 已取消）；
 * 全部成功 → TC 驱动 Confirm（营销落使用记录、库存完成预占、订单 20 待支付 + 超时事件）。</p>
 *
 * <p>约束：不跨 RPC 持有本地 DB 事务（DDL 约束 2）——本地事务仅存在于
 * OrderCreateTccActionImpl.tryCreate 内部；全局一致性由 Seata 保证。</p>
 */
@Component
@RequiredArgsConstructor
public class GlobalOrderCreateExecutor {

    private final MarketingBenefitTccGateway marketingBenefitTccGateway;

    private final InventoryReservationTccGateway inventoryReservationTccGateway;

    private final OrderCreateTccAction orderCreateTccAction;

    @GlobalTransactional(rollbackFor = Exception.class)
    public OrderDraft execute(OrderDraft draft) {
        // ① 营销权益锁定（零优惠不建分支：快照保持试算态，10 分钟自然过期）
        if (hasBenefit(draft)) {
            String orderGroupNo = draft.getGroup() != null
                    ? draft.getGroup().getGroupNo() : draft.getOrders().get(0).getOrderNo();
            if (!marketingBenefitTccGateway.tryLock(draft.getTenantId(),
                    draft.getCalculationNo(), orderGroupNo)) {
                throw new OrderBusinessException(OrderErrorCode.ORDER_SETTLEMENT_EXPIRED,
                        Map.of("rule", "结算试算结果已失效或不可锁定，请重新结算",
                                "calculationNo", String.valueOf(draft.getCalculationNo())));
            }
        }
        // ② 库存冻结 + ③ 本地订单落库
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

    /**
     * 是否存在营销优惠：无优惠（无活动无券）时不建立营销 TCC 分支。
     */
    private boolean hasBenefit(OrderDraft draft) {
        return draft.getCalculationNo() != null && draft.getOrders().stream()
                .anyMatch(order -> order.getAmount() != null && order.getAmount().discountAmount() > 0);
    }
}
