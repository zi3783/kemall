package com.kemall.seckill.skuquota.controller.dto;

/**
 * 秒杀商品配额创建/修改请求体（价格与金额单位为分）。
 */
public record SkuQuotaUpsertRequest(Long spuId,
                                    Long skuId,
                                    String skuName,
                                    String currency,
                                    Long originPrice,
                                    Long seckillPrice,
                                    Integer quotaTotal,
                                    Integer limitPerUser,
                                    Integer sortNo) {
}
