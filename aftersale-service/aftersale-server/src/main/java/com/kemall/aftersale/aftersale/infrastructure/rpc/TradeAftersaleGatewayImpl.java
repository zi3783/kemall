package com.kemall.aftersale.aftersale.infrastructure.rpc;

import com.kemall.aftersale.aftersale.domain.gateway.TradeAftersaleGateway;
import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.trade.api.rpc.AftersaleRpcService;
import com.kemall.trade.api.rpc.dto.AfterSaleLockRpcRequest;
import com.kemall.trade.api.rpc.dto.AfterSaleSnapshotRpc;
import com.kemall.trade.api.rpc.dto.AftersaleRefundRpcRequest;
import com.kemall.trade.api.rpc.dto.AftersaleRefundRpcResult;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Trade 售后能力网关 Dubbo 实现。
 *
 * <p>retries=0：快照外的调用均为写操作或结果未知敏感操作，重试交由调用方
 * 以幂等键显式重放。BusinessException（Trade 业务拒绝）原样透传；
 * 其余异常（网络/超时/序列化）统一转换为系统错误。</p>
 */
@Slf4j
@Component
public class TradeAftersaleGatewayImpl implements TradeAftersaleGateway {

    @DubboReference(check = false, timeout = 8000, retries = 0)
    private AftersaleRpcService aftersaleRpcService;

    @Override
    public AfterSaleSnapshotRpc snapshot(long tenantId, long shopId, String orderNo) {
        try {
            return aftersaleRpcService.snapshot(tenantId, shopId, orderNo);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("[AFTERSALE][RPC] Trade 快照失败 tenantId={} shopId={} orderNo={}: {}",
                    tenantId, shopId, orderNo, e.getMessage());
            throw systemError("snapshot", orderNo, e);
        }
    }

    @Override
    public AfterSaleSnapshotRpc lockQuantity(String idempotencyKey, AfterSaleLockRpcRequest request) {
        try {
            return aftersaleRpcService.lockQuantity(idempotencyKey, request);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("[AFTERSALE][RPC] Trade 售后数量预留失败 aftersaleNo={}: {}",
                    request.getAftersaleNo(), e.getMessage());
            throw systemError("lockQuantity", request.getAftersaleNo(), e);
        }
    }

    @Override
    public AfterSaleSnapshotRpc releaseQuantity(long tenantId, String aftersaleNo) {
        try {
            return aftersaleRpcService.releaseQuantity(tenantId, aftersaleNo);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("[AFTERSALE][RPC] Trade 售后数量释放失败 aftersaleNo={}: {}",
                    aftersaleNo, e.getMessage());
            throw systemError("releaseQuantity", aftersaleNo, e);
        }
    }

    @Override
    public AftersaleRefundRpcResult createRefund(String idempotencyKey, AftersaleRefundRpcRequest request) {
        try {
            return aftersaleRpcService.createRefund(idempotencyKey, request);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("[AFTERSALE][RPC] Trade 退款单创建失败 orderNo={}: {}",
                    request.getOrderNo(), e.getMessage());
            throw systemError("createRefund", request.getOrderNo(), e);
        }
    }

    private BusinessException systemError(String action, String bizKey, Exception cause) {
        return new BusinessException(ErrorCodes.SYSTEM_ERROR,
                Map.of("action", action, "service", "trade-service",
                        "bizKey", String.valueOf(bizKey),
                        "reason", String.valueOf(cause.getMessage())));
    }
}
