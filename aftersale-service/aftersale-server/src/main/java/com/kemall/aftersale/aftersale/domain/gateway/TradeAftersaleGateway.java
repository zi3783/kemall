package com.kemall.aftersale.aftersale.domain.gateway;

import com.kemall.trade.api.rpc.dto.AfterSaleLockRpcRequest;
import com.kemall.trade.api.rpc.dto.AfterSaleSnapshotRpc;
import com.kemall.trade.api.rpc.dto.AftersaleRefundRpcRequest;
import com.kemall.trade.api.rpc.dto.AftersaleRefundRpcResult;

/**
 * Trade 售后能力网关端口（Dubbo）。
 *
 * <p>覆盖四条链路：订单售后快照（锁定订单行读取）、售后数量预留/释放、
 * 退款单创建（复用 Trade 退款链路）。实现方负责把 RPC 系统级异常转换为
 * 本域异常；Trade 侧业务异常（订单不可售后、余量不足等）原样透传。</p>
 */
public interface TradeAftersaleGateway {

    /**
     * 查询订单售后快照（Trade 锁订单行）：明细含价格快照与可售后余量。
     */
    AfterSaleSnapshotRpc snapshot(long tenantId, long shopId, String orderNo);

    /**
     * 预留售后数量（幂等按 request.aftersaleNo 裁决）：返回预留后的最新快照。
     */
    AfterSaleSnapshotRpc lockQuantity(String idempotencyKey, AfterSaleLockRpcRequest request);

    /**
     * 释放售后数量（幂等）：审核拒绝/取消售后时调用。
     */
    AfterSaleSnapshotRpc releaseQuantity(long tenantId, String aftersaleNo);

    /**
     * 创建退款单（幂等）：同步返回退款结果；结果未知时以同一幂等键重试。
     */
    AftersaleRefundRpcResult createRefund(String idempotencyKey, AftersaleRefundRpcRequest request);
}
