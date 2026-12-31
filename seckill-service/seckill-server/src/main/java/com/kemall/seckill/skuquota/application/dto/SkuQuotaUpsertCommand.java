package com.kemall.seckill.skuquota.application.dto;

/**
 * 秒杀商品配额创建/修改命令（金额与价格单位均为分）。
 */
public record SkuQuotaUpsertCommand(Long spuId,
                                    Long skuId,
                                    String skuName,
                                    String currency,
                                    Long originPrice,
                                    Long seckillPrice,
                                    Integer quotaTotal,
                                    Integer limitPerUser,
                                    Integer sortNo) {

    public int limitPerUserOrDefault() {
        return limitPerUser == null || limitPerUser < 1 ? 1 : limitPerUser;
    }

    public int sortNoOrDefault() {
        return sortNo == null ? 0 : sortNo;
    }
}
