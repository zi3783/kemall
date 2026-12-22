package com.kemall.trade.rpc;

import com.kemall.trade.api.rpc.AftersaleRpcService;
import com.kemall.trade.api.rpc.dto.AfterSaleLockRpcRequest;
import com.kemall.trade.api.rpc.dto.AfterSaleSnapshotRpc;
import com.kemall.trade.api.rpc.dto.AftersaleRefundRpcRequest;
import com.kemall.trade.api.rpc.dto.AftersaleRefundRpcResult;
import com.kemall.trade.order.application.service.AftersaleCommandAppService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboService;

/**
 * 售后服务 RPC Provider：订单快照 / 数量预留释放 / 创建退款单。
 */
@Slf4j
@DubboService
@RequiredArgsConstructor
public class AftersaleRpcServiceImpl implements AftersaleRpcService {

    private final AftersaleCommandAppService aftersaleCommandAppService;

    @Override
    public AfterSaleSnapshotRpc snapshot(Long tenantId, Long shopId, String orderNo) {
        return aftersaleCommandAppService.snapshot(tenantId, shopId, orderNo);
    }

    @Override
    public AfterSaleSnapshotRpc lockQuantity(String idempotencyKey, AfterSaleLockRpcRequest request) {
        return aftersaleCommandAppService.lockQuantity(idempotencyKey, request);
    }

    @Override
    public AfterSaleSnapshotRpc releaseQuantity(Long tenantId, String aftersaleNo) {
        return aftersaleCommandAppService.releaseQuantity(tenantId, aftersaleNo);
    }

    @Override
    public AftersaleRefundRpcResult createRefund(String idempotencyKey, AftersaleRefundRpcRequest request) {
        return aftersaleCommandAppService.createRefund(idempotencyKey, request);
    }
}
