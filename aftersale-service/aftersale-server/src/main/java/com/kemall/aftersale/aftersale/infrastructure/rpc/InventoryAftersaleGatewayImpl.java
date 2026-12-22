package com.kemall.aftersale.aftersale.infrastructure.rpc;

import com.kemall.aftersale.aftersale.domain.exception.AftersaleBusinessException;
import com.kemall.aftersale.aftersale.domain.exception.AftersaleErrorCode;
import com.kemall.aftersale.aftersale.domain.gateway.InventoryAftersaleGateway;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.inventory.api.rpc.InventoryOrderRpcService;
import com.kemall.inventory.api.rpc.dto.StockAftersaleInboundLineRpc;
import com.kemall.inventory.api.rpc.dto.StockAftersaleInboundRpcResult;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Inventory 售后能力网关 Dubbo 实现。
 *
 * <p>retries=0：入库为写操作且结果未知敏感（超时后结果不确定），重试交由调用方
 * 以同一幂等键显式重放（Inventory 侧按幂等键重放首次结果）。Inventory 业务拒绝
 * （BusinessException）原样透传；其余异常（网络/超时/序列化）统一转换为
 * 退货入库失败（52081）。</p>
 */
@Slf4j
@Component
public class InventoryAftersaleGatewayImpl implements InventoryAftersaleGateway {

    @DubboReference(check = false, timeout = 8000, retries = 0)
    private InventoryOrderRpcService inventoryOrderRpcService;

    @Override
    public StockAftersaleInboundRpcResult aftersaleInbound(String idempotencyKey, long tenantId, long shopId,
                                                           String aftersaleNo,
                                                           StockAftersaleInboundLineRpc line) {
        try {
            return inventoryOrderRpcService.aftersaleInbound(idempotencyKey, tenantId, shopId,
                    aftersaleNo, line);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("[AFTERSALE][RPC] Inventory 售后入库失败 tenantId={} shopId={} aftersaleNo={}: {}",
                    tenantId, shopId, aftersaleNo, e.getMessage());
            throw new AftersaleBusinessException(AftersaleErrorCode.INBOUND_RPC_FAILED,
                    Map.of("aftersaleNo", String.valueOf(aftersaleNo),
                            "service", "inventory-service",
                            "reason", String.valueOf(e.getMessage())));
        }
    }
}
