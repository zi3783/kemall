package com.kemall.trade.order.domain.gateway;

import com.kemall.inventory.api.rpc.dto.ReservationRpcInfo;

/**
 * 库存预占操作网关（非 TCC：支付后扣减、超时/取消释放）。
 */
public interface InventoryReservationGateway {

    /**
     * 按订单号释放预占（超时关闭场景，幂等键固定保证重放一致）。
     */
    ReservationRpcInfo releaseByOrder(long tenantId, long shopId, String idempotencyKey, String orderNo);
}
