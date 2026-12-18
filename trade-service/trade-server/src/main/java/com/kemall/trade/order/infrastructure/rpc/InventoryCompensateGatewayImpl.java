package com.kemall.trade.order.infrastructure.rpc;

import com.kemall.inventory.api.rpc.InventoryOrderRpcService;
import com.kemall.inventory.api.rpc.dto.StockCompensateLineRpc;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.gateway.InventoryCompensateGateway;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 库存补偿入库网关 Dubbo 实现（已支付订单退款成功后调用）。
 */
@Component
public class InventoryCompensateGatewayImpl implements InventoryCompensateGateway {

    @DubboReference(check = false, timeout = 8000, retries = 0)
    private InventoryOrderRpcService inventoryOrderRpcService;

    @Override
    public void compensate(String idempotencyKey, long tenantId, long shopId, String orderNo,
                           List<StockCompensateLineRpc> lines) {
        try {
            inventoryOrderRpcService.compensate(idempotencyKey, tenantId, shopId, orderNo, lines);
        } catch (Exception e) {
            throw new OrderBusinessException(OrderErrorCode.ORDER_COMPENSATE_FAILED,
                    Map.of("service", "inventory-service", "orderNo", orderNo,
                            "reason", String.valueOf(e.getMessage())));
        }
    }
}
