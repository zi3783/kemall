package com.kemall.aftersale.aftersale.domain.gateway;

import com.kemall.inventory.api.rpc.dto.StockAftersaleInboundLineRpc;
import com.kemall.inventory.api.rpc.dto.StockAftersaleInboundRpcResult;

/**
 * Inventory 售后能力网关端口（Dubbo）。
 *
 * <p>覆盖售后退货入库链路：验收通过数量触发实物在库累加，仓库由
 * Inventory 侧定位（店铺自有启用仓按 warehouseId 升序取第一个）。
 * 实现方负责把 RPC 系统级异常转换为本域异常；Inventory 侧业务异常
 * （SKU 不存在、数量非法等）原样透传。</p>
 */
public interface InventoryAftersaleGateway {

    /**
     * 售后退货入库（逐明细幂等）。
     *
     * <p>幂等键建议 {@code AFTERSALE-INBOUND:{aftersaleNo}:{aftersaleItemId}}：
     * 同键同参重放返回首次结果（含库存操作单号），异参拒绝——即同一售后明细
     * 仅允许一次成功入库（多轮验收修正不支持对已入库明细重复通过）。</p>
     *
     * @return 库存操作单号 + 实际入库仓库 + 归属店铺（售后侧留痕 aftersale_inventory_record）
     */
    StockAftersaleInboundRpcResult aftersaleInbound(String idempotencyKey, long tenantId, long shopId,
                                                    String aftersaleNo, StockAftersaleInboundLineRpc line);
}
