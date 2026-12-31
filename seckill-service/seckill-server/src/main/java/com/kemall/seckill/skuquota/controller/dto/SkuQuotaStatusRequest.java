package com.kemall.seckill.skuquota.controller.dto;

/**
 * 秒杀商品配额状态变更请求体（0 待启用 / 1 启用 / 2 停用）。
 */
public record SkuQuotaStatusRequest(Integer status) {
}
