package com.kemall.inventory.api.rpc;

import com.kemall.inventory.api.rpc.dto.ReservationRpcInfo;
import com.kemall.inventory.api.rpc.dto.ReserveStockRpcRequest;
import com.kemall.inventory.api.rpc.dto.StockDetailRpcInfo;
import com.kemall.inventory.api.rpc.dto.StockSummaryRpcInfo;

import java.util.List;
import java.util.Map;

/**
 * 订单链路库存 RPC 契约（Dubbo，C 端）。
 *
 * <p>面向订单服务 / 商品详情聚合服务等内部调用方。消费者 token 不含
 * tenantId/shopId，故本契约所有方法的租户上下文由调用方显式传入，
 * Provider 侧通过 iam-service 校验 shop↔tenant 归属与双方状态后执行，
 * <b>不做 @PreAuthorize 权限码校验</b>（消费者无库存权限码）。</p>
 *
 * <p>预占链路为 TCC 语义：{@code reserve}=Try（冻结可用量）、
 * {@code deduct}=Confirm（实物与预占同减）、{@code release}=Cancel（解冻）。
 * 所有写操作幂等，{@code idempotencyKey} 建议 = 订单号；超时由 Provider 侧
 * 定时任务过期释放兜底。空回滚由编排方（订单服务）状态规避：仅在 reserve
 * 成功后才会发起 release。</p>
 */
public interface InventoryOrderRpcService {

    /**
     * 单 SKU 店铺可见库存跨仓明细（店铺级 + 同租户共享级）。
     */
    List<StockDetailRpcInfo> queryAvailable(long tenantId, long shopId, long skuId);

    /**
     * 批量 SKU 店铺可见库存汇总，单次 ≤100。
     */
    Map<Long, StockSummaryRpcInfo> batchQueryAvailable(long tenantId, long shopId, List<Long> skuIds);

    /**
     * 创建预占（TCC Try，all-or-nothing）。
     * request.tenantId / request.shopId 必填，shopId > 0。
     */
    ReservationRpcInfo reserve(String idempotencyKey, ReserveStockRpcRequest request);

    /**
     * 预占扣减（TCC Confirm）。
     */
    ReservationRpcInfo deduct(String idempotencyKey, long tenantId, long shopId, String reservationNo);

    /**
     * 预占释放（TCC Cancel）。
     */
    ReservationRpcInfo release(String idempotencyKey, long tenantId, long shopId, String reservationNo);
}
