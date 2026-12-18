package com.kemall.trade.order.infrastructure.rpc;

import com.kemall.inventory.api.rpc.dto.ReservationRpcInfo;
import com.kemall.inventory.api.rpc.dto.ReserveOrderLineRpc;
import com.kemall.inventory.api.rpc.dto.ReserveStockRpcRequest;
import com.kemall.inventory.api.rpc.tcc.InventoryReservationTccRpcService;
import com.kemall.trade.order.domain.exception.OrderBusinessException;
import com.kemall.trade.order.domain.exception.OrderErrorCode;
import com.kemall.trade.order.domain.gateway.InventoryReservationTccGateway;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 库存预占 TCC 网关 Dubbo 实现。
 *
 * <p>必须在 Seata 全局事务内调用：xid 由 Seata Dubbo 过滤器自动透传，
 * Provider 侧注册为 TCC 分支（fence 模式）。</p>
 */
@Component
public class InventoryReservationTccGatewayImpl implements InventoryReservationTccGateway {

    @DubboReference(check = false, timeout = 8000, retries = 0)
    private InventoryReservationTccRpcService inventoryReservationTccRpcService;

    @Override
    public ReservationRpcInfo tryFreeze(long tenantId, long shopId, String orderNo, String idempotencyKey,
                                        List<ReserveOrderLineRpc> lines, LocalDateTime expireAt) {
        ReserveStockRpcRequest request = new ReserveStockRpcRequest();
        request.setOrderNo(orderNo);
        request.setExpireAt(expireAt);
        request.setLines(lines);
        try {
            return inventoryReservationTccRpcService.tryReserve(
                    null, tenantId, shopId, orderNo, idempotencyKey, request);
        } catch (Exception e) {
            // 抛出即触发全局回滚（TC 驱动各分支 Cancel 解冻），异常信息保留上游语义
            throw new OrderBusinessException(OrderErrorCode.ORDER_UPSTREAM_RPC_FAILED,
                    Map.of("service", "inventory-service", "orderNo", orderNo,
                            "reason", String.valueOf(e.getMessage())));
        }
    }
}
