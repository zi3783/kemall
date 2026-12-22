package com.kemall.trade.api.rpc;

import com.kemall.trade.api.rpc.dto.AfterSaleLockRpcRequest;
import com.kemall.trade.api.rpc.dto.AfterSaleSnapshotRpc;
import com.kemall.trade.api.rpc.dto.AftersaleRefundRpcRequest;
import com.kemall.trade.api.rpc.dto.AftersaleRefundRpcResult;

/**
 * 售后服务 RPC 契约（Dubbo）。
 *
 * <p>Trade 为 aftersale-service 提供订单快照、售后数量预留/释放与退款单创建四条链路；
 * 预留通过 {@code trade_order_item.after_sale_locked_qty} 记账 + {@code after_sale_lock}
 * 明细记录实现跨服务累计防并发（同一订单的并发申请由明细行锁串行化）。</p>
 *
 * <p>通用约定：</p>
 * <ul>
 *   <li>预留/释放均为幂等操作：预留按 {@code aftersaleNo} 记录存在性裁决
 *       （同单同参重放返回快照，异参拒绝）；释放对已释放/未占用的售后单直接返回快照；</li>
 *   <li>退款复用 Trade 既有退款链路（退款单 2 处理中 → Pay 退款 → 3 成功），
 *       幂等键由调用方传入（建议 {@code AFTERSALE-REFUND:{aftersaleNo}}）；</li>
 *   <li>退款失败（4）后售后侧可持同一幂等键重试或换键重试；金额守恒由 Trade CHECK 约束兜底。</li>
 * </ul>
 */
public interface AftersaleRpcService {

    /**
     * 查询订单售后快照（锁定订单行）：
     * 校验订单存在且已支付（30/40/50 可售后），返回明细的可售后余量。
     */
    AfterSaleSnapshotRpc snapshot(Long tenantId, Long shopId, String orderNo);

    /**
     * 预留售后数量（幂等，按 aftersaleNo 裁决）：
     * 事务内锁订单与明细行，校验余量后累加 after_sale_locked_qty 并落 after_sale_lock 记录。
     *
     * @return 预留成功后的最新订单快照
     */
    AfterSaleSnapshotRpc lockQuantity(String idempotencyKey, AfterSaleLockRpcRequest request);

    /**
     * 释放售后数量（幂等）：按售后单号释放全部未释放占用，明细列减回。
     *
     * @return 释放后的最新订单快照
     */
    AfterSaleSnapshotRpc releaseQuantity(Long tenantId, String aftersaleNo);

    /**
     * 创建退款单（幂等）：复用 Trade 退款链路（退款单 + Pay 退款 + 库存补偿），
     * 同步返回退款结果；结果未知时以同一幂等键重试。
     */
    AftersaleRefundRpcResult createRefund(String idempotencyKey, AftersaleRefundRpcRequest request);
}
