package com.kemall.inventory.api.rpc.tcc;

import com.kemall.inventory.api.rpc.dto.ReservationRpcInfo;
import com.kemall.inventory.api.rpc.dto.ReserveStockRpcRequest;
import org.apache.seata.rm.tcc.api.BusinessActionContext;
import org.apache.seata.rm.tcc.api.BusinessActionContextParameter;

/**
 * 库存预占 TCC 分支契约（Dubbo）。
 *
 * <p>下单全局事务（TM = trace-service）的库存参与方：</p>
 * <ul>
 *   <li>Try：冻结库存，reserved_qty += q，预占记录 FROZEN(0)，all-or-nothing；</li>
 *   <li>Confirm：FROZEN(0) → RESERVED(1) 完成预占，<b>不扣减库存、不变更数量</b>；</li>
 *   <li>Cancel：FROZEN(0) → RELEASED(3)，按冻结明细快照回减 reserved_qty。</li>
 * </ul>
 *
 * <p>二阶段通过 {@code xid + branchId} 由 fence 框架防护（空回滚/悬挂/重试幂等）；
 * 业务定位使用 Try 入参中持久化的 {@code tenantId/shopId/orderNo}
 * （stock_reservation 的 uk_shop_order 唯一键）。支付成功后的扣减、超时关闭后的释放
 * 仍走既有 {@code InventoryOrderRpcService.deduct/release}。</p>
 */
public interface InventoryReservationTccRpcService {

    /**
     * TCC Try：冻结库存。
     *
     * @param context        Seata 上下文（xid 由 Dubbo 过滤器透传）
     * @param tenantId       租户 ID（二阶段定位参数，持久化到 actionContext）
     * @param shopId         下单店铺 ID（二阶段定位参数）
     * @param orderNo        订单号（二阶段定位参数，同时写入 request.orderNo）
     * @param idempotencyKey 幂等键（与订单号同链路）
     * @param request        预占明细（行 ≤100，过期时间空则默认 30 分钟）
     * @return 冻结结果（含 reservationNo/reservationId）
     */
    ReservationRpcInfo tryReserve(BusinessActionContext context,
                                  @BusinessActionContextParameter(paramName = "tenantId") long tenantId,
                                  @BusinessActionContextParameter(paramName = "shopId") long shopId,
                                  @BusinessActionContextParameter(paramName = "orderNo") String orderNo,
                                  @BusinessActionContextParameter(paramName = "idempotencyKey") String idempotencyKey,
                                  ReserveStockRpcRequest request);

    /**
     * TCC Confirm：完成预占（仅状态迁移，幂等）。
     */
    boolean confirmReserve(BusinessActionContext context);

    /**
     * TCC Cancel：解冻回减（幂等）。
     */
    boolean cancelReserve(BusinessActionContext context);
}
