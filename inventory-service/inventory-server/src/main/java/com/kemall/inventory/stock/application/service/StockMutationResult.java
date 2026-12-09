package com.kemall.inventory.stock.application.service;

import com.kemall.inventory.api.dto.stock.StockDetailInfo;

/**
 * 库存变更结果：变更后明细 + 变更前数量快照 + 库存归属。
 *
 * <p>{@code stockShopId} 为实际库存归属店铺（来自仓库归属，0=租户共享）。
 * 操作店铺（发起方）由调用方上下文决定，与库存归属分离记录。</p>
 *
 * @param after          变更后库存明细
 * @param beforeOnHand   变更前实物在库数量
 * @param beforeReserved 变更前预占数量
 * @param stockShopId    实际库存归属店铺（0=租户共享）
 */
public record StockMutationResult(StockDetailInfo after, long beforeOnHand, long beforeReserved, long stockShopId) {
}
