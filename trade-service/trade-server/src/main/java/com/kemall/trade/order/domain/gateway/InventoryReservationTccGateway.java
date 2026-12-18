package com.kemall.trade.order.domain.gateway;

import com.kemall.inventory.api.rpc.dto.ReservationRpcInfo;
import com.kemall.inventory.api.rpc.dto.ReserveOrderLineRpc;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 库存预占 TCC 网关（domain 端口，infra 层 Dubbo 实现）。
 *
 * <p>下单全局事务内调用：Try 冻结库存；Confirm/Cancel 由 TC 驱动，不经本网关。</p>
 */
public interface InventoryReservationTccGateway {

    /**
     * TCC Try：冻结库存（all-or-nothing）。
     *
     * @param idempotencyKey 幂等键（= 订单号）
     * @param expireAt       预占过期时间（= 订单支付截止时间）
     */
    ReservationRpcInfo tryFreeze(long tenantId, long shopId, String orderNo, String idempotencyKey,
                                 List<ReserveOrderLineRpc> lines, LocalDateTime expireAt);
}
