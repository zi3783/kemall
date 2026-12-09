package com.kemall.inventory.api.rpc;

import com.kemall.inventory.api.rpc.dto.StockAdjustRpcRequest;
import com.kemall.inventory.api.rpc.dto.StockBatchQueryRpcRequest;
import com.kemall.inventory.api.rpc.dto.StockDetailRpcInfo;
import com.kemall.inventory.api.rpc.dto.StockInboundRpcRequest;
import com.kemall.inventory.api.rpc.dto.StockInitializeRpcRequest;
import com.kemall.inventory.api.rpc.dto.StockSummaryRpcInfo;

import java.util.List;
import java.util.Map;

/**
 * 库存 RPC 契约（Dubbo）。
 *
 * <p>租户 / 店铺上下文由调用方通过 Dubbo attachment 透传 JWT，Provider 侧重建
 * 安全上下文后由 {@code @PreAuthorize} 校验权限；无 token 的系统内部调用
 * 会被方法权限拦截。</p>
 *
 * <p>写操作（initialize / inbound / adjust）为幂等操作，调用方须传入唯一的
 * {@code idempotencyKey}（建议 = 业务单号），同 key 重复调用返回首次结果。</p>
 */
public interface InventoryStockRpcService {

    /**
     * 单 SKU 跨仓库存明细。
     */
    List<StockDetailRpcInfo> queryBySku(long skuId);

    /**
     * 批量 SKU 库存查询（返回每仓明细聚合后的 SKU 汇总，单次上限 100）。
     */
    Map<Long, StockSummaryRpcInfo> batchQuery(StockBatchQueryRpcRequest request);

    /**
     * 库存初始化（幂等）：同键已存在时返回现有库存。
     *
     * @param idempotencyKey 幂等键（建议 = 业务单号）
     */
    StockDetailRpcInfo initialize(String idempotencyKey, StockInitializeRpcRequest request);

    /**
     * 库存入库（幂等）：实物在库原子累加。
     *
     * @param idempotencyKey 幂等键（建议 = 业务单号）
     */
    StockDetailRpcInfo inbound(String idempotencyKey, StockInboundRpcRequest request);

    /**
     * 库存调整（幂等，增量）：可用量不足时拒绝。
     *
     * @param idempotencyKey 幂等键（建议 = 业务单号）
     */
    StockDetailRpcInfo adjust(String idempotencyKey, StockAdjustRpcRequest request);
}
