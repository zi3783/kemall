package com.kemall.trace.order.infrastructure.rpc;

import com.kemall.inventory.api.rpc.InventoryOrderRpcService;
import com.kemall.inventory.api.rpc.dto.ReservationRpcInfo;
import com.kemall.trace.order.domain.exception.OrderBusinessException;
import com.kemall.trace.order.domain.exception.OrderErrorCode;
import com.kemall.trace.order.domain.gateway.InventoryReservationGateway;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 库存预占操作网关 Dubbo 实现。
 */
@Component
public class InventoryReservationGatewayImpl implements InventoryReservationGateway {

    @DubboReference(check = false, timeout = 8000, retries = 0)
    private InventoryOrderRpcService inventoryOrderRpcService;

    @Override
    public ReservationRpcInfo releaseByOrder(long tenantId, long shopId, String idempotencyKey, String orderNo) {
        try {
            return inventoryOrderRpcService.releaseByOrder(idempotencyKey, tenantId, shopId, orderNo);
        } catch (Exception e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_UPSTREAM_RPC_FAILED,
                    Map.of("service", "inventory-service", "orderNo", orderNo,
                            "reason", String.valueOf(e.getMessage())));
        }
    }
}
