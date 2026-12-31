package com.kemall.seckill.purchase.controller.dto;

/**
 * 抢购请求体（请求号走 Idempotency-Key 请求头，用户取自 JWT）。
 */
public record PurchaseRequest(Long seckillSkuId, Integer quantity) {
}
