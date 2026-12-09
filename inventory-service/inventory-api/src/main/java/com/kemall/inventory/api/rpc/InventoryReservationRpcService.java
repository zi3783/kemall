package com.kemall.inventory.api.rpc;

import com.kemall.inventory.api.rpc.dto.ReservationRpcInfo;
import com.kemall.inventory.api.rpc.dto.ReserveStockRpcRequest;

/**
 * 库存预占 RPC 契约（Dubbo）。
 *
 * <p>预占须店铺发起（shopId > 0），all-or-nothing 语义：任一行可用量不足则整体失败。
 * 扣减 / 释放按预占编号操作，状态机终态不可重复迁移。</p>
 *
 * <p>所有操作均为幂等，调用方须传入唯一的 {@code idempotencyKey}
 * （建议 = 订单号或预占操作单号）。</p>
 */
public interface InventoryReservationRpcService {

    /**
     * 创建预占（all-or-nothing）。
     *
     * @param idempotencyKey 幂等键（建议 = 订单号）
     */
    ReservationRpcInfo reserve(String idempotencyKey, ReserveStockRpcRequest request);

    /**
     * 预占扣减：按原始分配明细同时减少实物与预占。
     *
     * @param idempotencyKey 幂等键（建议 = 订单号）
     * @param reservationNo  预占编号
     */
    ReservationRpcInfo deduct(String idempotencyKey, String reservationNo);

    /**
     * 预占释放：按原始分配明细释放预占量。
     *
     * @param idempotencyKey 幂等键（建议 = 订单号）
     * @param reservationNo  预占编号
     */
    ReservationRpcInfo release(String idempotencyKey, String reservationNo);
}
