package com.kemall.inventory.api.rpc;

import com.kemall.inventory.api.rpc.dto.ReservationRpcInfo;
import com.kemall.inventory.api.rpc.dto.ReserveStockRpcRequest;
import com.kemall.inventory.api.rpc.dto.StockAftersaleInboundLineRpc;
import com.kemall.inventory.api.rpc.dto.StockAftersaleInboundRpcResult;
import com.kemall.inventory.api.rpc.dto.StockCompensateLineRpc;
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
 * <p>本契约为下单后的业务操作（非 Seata TCC 分支）：{@code reserve} 为直接预占、
 * {@code deduct} 支付成功扣减、{@code release} 超时/取消释放。
 * 下单全局事务的 TCC 分支见 {@code InventoryReservationTccRpcService}。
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

    /**
     * 按订单号释放预占（超时关闭/未支付取消）。
     *
     * <p>订单侧仅持久化 reservationId 时无法给出 reservationNo，
     * 以 uk_shop_order(tenant_id, shop_id, order_no) 定位预占记录。
     * 幂等：同键同参重放返回首次结果；已释放/已过期按既有结果返回。</p>
     */
    ReservationRpcInfo releaseByOrder(String idempotencyKey, long tenantId, long shopId, String orderNo);

    /**
     * 按订单补偿入库（已支付订单退款成功后调用）。
     *
     * <p>仓库由 Provider 按该订单预占明细的分配快照定位（同 SKU 多仓按 warehouseId 升序消耗），
     * 只累加实物在库量，不触碰预占量，也不迁移预占状态（幂等性由库存操作幂等键保证）。
     * 因此禁止用本方法替代已扣减预占的释放。</p>
     *
     * @param idempotencyKey 幂等键（建议 = 订单号 + 退款批次号）
     * @param lines          本次补偿的 SKU 与数量（与退款明细一致）
     */
    void compensate(String idempotencyKey, long tenantId, long shopId, String orderNo,
                    List<StockCompensateLineRpc> lines);

    /**
     * 售后退货入库（售后服务调用，逐明细幂等）。
     *
     * <p>仓库由 Provider 定位：店铺自有启用仓按 warehouseId 升序取第一个
     * （库存行不存在时自动初始化为 0 后累加）。幂等键建议 =
     * {@code AFTERSALE-INBOUND:{aftersaleNo}:{aftersaleItemId}}，同键同参重放
     * 返回首次结果（含库存操作单号），异参拒绝。</p>
     *
     * @param idempotencyKey 幂等键
     * @param aftersaleNo    售后单号（落 stock_operation.biz_no / stock_log.biz_no 便于追溯）
     * @param line           本次入库的 SKU 与数量（验收通过数量）
     * @return 库存操作单号 + 实际入库仓库 + 归属店铺 + 入库后在库量
     */
    StockAftersaleInboundRpcResult aftersaleInbound(String idempotencyKey, long tenantId, long shopId,
                                                    String aftersaleNo, StockAftersaleInboundLineRpc line);
}
