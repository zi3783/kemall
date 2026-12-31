package com.kemall.seckill.skuquota.domain.model;

import com.kemall.seckill.error.SeckillBusinessException;
import com.kemall.seckill.error.SeckillErrorCode;
import lombok.Builder;
import lombok.Getter;

import java.util.Map;

/**
 * 秒杀商品配额（一个活动下每个 SKU 一条）。
 *
 * <p>本对象只保存运营配置（配额总量、秒杀价、限购数）；
 * 可用配额与已售数量都在 Redis，预热时按 {@code quotaTotal} 切分为多个库存桶。</p>
 */
@Getter
@Builder(toBuilder = true)
public class SkuQuota {

    private final Long id;

    private final Long tenantId;

    private final Long shopId;

    private final Long activityId;

    private final Long spuId;

    private final Long skuId;

    private final String skuName;

    private final String currency;

    /** 原价（分） */
    private final long originPrice;

    /** 秒杀价（分） */
    private final long seckillPrice;

    /** 配额总量（Redis 桶库存之和的初值） */
    private final int quotaTotal;

    /** 每人限购数量 */
    private final int limitPerUser;

    private final int sortNo;

    private final SkuQuotaStatus status;

    /** 库存桶数量：预热时由 quotaTotal / maxPerBucket 计算并回写 */
    private final int bucketCount;

    private final int version;

    public static SkuQuota create(Long id, Long tenantId, Long shopId, Long activityId, Long spuId,
                                  Long skuId, String skuName, String currency, long originPrice,
                                  long seckillPrice, int quotaTotal, int limitPerUser, int sortNo) {
        validate(originPrice, seckillPrice, quotaTotal, limitPerUser);
        return SkuQuota.builder()
                .id(id)
                .tenantId(tenantId)
                .shopId(shopId == null ? 0L : shopId)
                .activityId(activityId)
                .spuId(spuId)
                .skuId(skuId)
                .skuName(skuName)
                .currency(currency)
                .originPrice(originPrice)
                .seckillPrice(seckillPrice)
                .quotaTotal(quotaTotal)
                .limitPerUser(limitPerUser)
                .sortNo(sortNo)
                .status(SkuQuotaStatus.PENDING)
                .bucketCount(1)
                .version(0)
                .build();
    }

    /**
     * 修改配置（价格/配额/限购/排序/名称）。
     */
    public SkuQuota updateConfiguration(String skuName, long originPrice, long seckillPrice,
                                        int quotaTotal, int limitPerUser, int sortNo) {
        validate(originPrice, seckillPrice, quotaTotal, limitPerUser);
        return toBuilder()
                .skuName(skuName)
                .originPrice(originPrice)
                .seckillPrice(seckillPrice)
                .quotaTotal(quotaTotal)
                .limitPerUser(limitPerUser)
                .sortNo(sortNo)
                .version(version + 1)
                .build();
    }

    public SkuQuota changedStatus(SkuQuotaStatus next) {
        if (this.status == next) {
            return this;
        }
        return toBuilder().status(next).version(version + 1).build();
    }

    public SkuQuota withBucketCount(int bucketCount) {
        return toBuilder().bucketCount(bucketCount).build();
    }

    public void assertOwnership(long tenantId) {
        if (this.tenantId == null || this.tenantId != tenantId) {
            throw new SeckillBusinessException(SeckillErrorCode.SKU_QUOTA_NOT_FOUND,
                    Map.<String, Object>of("skuQuotaId", String.valueOf(id)));
        }
    }

    private static void validate(long originPrice, long seckillPrice, int quotaTotal, int limitPerUser) {
        if (seckillPrice <= 0 || originPrice < seckillPrice) {
            throw new SeckillBusinessException(SeckillErrorCode.SKU_QUOTA_INVALID,
                    Map.<String, Object>of("originPrice", originPrice, "seckillPrice", seckillPrice));
        }
        if (quotaTotal < 1) {
            throw new SeckillBusinessException(SeckillErrorCode.SKU_QUOTA_INVALID,
                    Map.<String, Object>of("quotaTotal", quotaTotal));
        }
        if (limitPerUser < 1) {
            throw new SeckillBusinessException(SeckillErrorCode.SKU_QUOTA_INVALID,
                    Map.<String, Object>of("limitPerUser", limitPerUser));
        }
    }
}
