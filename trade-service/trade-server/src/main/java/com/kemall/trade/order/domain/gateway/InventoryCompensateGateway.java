package com.kemall.trade.order.domain.gateway;

import com.kemall.inventory.api.rpc.dto.StockCompensateLineRpc;

import java.util.List;

/**
 * 库存补偿入库网关（domain 端口，infra 层 Dubbo 实现）。
 *
 * <p>已支付订单退款成功后，按退款明细执行<b>独立入库补偿</b>；
 * 禁止对已扣减（DEDUCTED）的预占执行释放（DDL 实现约束 4）。</p>
 */
public interface InventoryCompensateGateway {

    /**
     * 补偿入库（幂等）：仓库由 inventory 侧按预占明细快照定位。
     *
     * @param idempotencyKey 幂等键（建议 = 订单号 + 退款批次号）
     * @param lines          本次补偿的 SKU 与数量（与退款明细一致）
     */
    void compensate(String idempotencyKey, long tenantId, long shopId, String orderNo,
                    List<StockCompensateLineRpc> lines);
}
