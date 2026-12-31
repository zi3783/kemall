package com.kemall.seckill.skuquota.infrastructure.persistence;

import com.kemall.seckill.skuquota.domain.model.SkuQuota;
import com.kemall.seckill.skuquota.domain.model.SkuQuotaStatus;
import com.kemall.seckill.skuquota.domain.repository.SkuQuotaRepository;
import io.r2dbc.spi.Row;
import lombok.RequiredArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 秒杀商品配额仓储实现（R2DBC）。
 */
@Repository
@RequiredArgsConstructor
public class SkuQuotaRepositoryImpl implements SkuQuotaRepository {

    private static final String COLUMNS = "id, tenant_id, shop_id, activity_id, spu_id, sku_id, sku_name, currency, "
            + "origin_price, seckill_price, quota_total, limit_per_user, sort_no, status, bucket_count, version";

    private final DatabaseClient databaseClient;

    @Override
    public Mono<SkuQuota> insert(SkuQuota quota) {
        String sql = """
                INSERT INTO seckill_sku (id, tenant_id, shop_id, activity_id, spu_id, sku_id, sku_name, currency,
                    origin_price, seckill_price, quota_total, limit_per_user, sort_no, status, bucket_count, version)
                VALUES (:id, :tenantId, :shopId, :activityId, :spuId, :skuId, :skuName, :currency,
                    :originPrice, :seckillPrice, :quotaTotal, :limitPerUser, :sortNo, :status, :bucketCount, :version)
                """;
        return databaseClient.sql(sql)
                .bind("id", quota.getId())
                .bind("tenantId", quota.getTenantId())
                .bind("shopId", quota.getShopId())
                .bind("activityId", quota.getActivityId())
                .bind("spuId", quota.getSpuId())
                .bind("skuId", quota.getSkuId())
                .bind("skuName", quota.getSkuName())
                .bind("currency", quota.getCurrency())
                .bind("originPrice", quota.getOriginPrice())
                .bind("seckillPrice", quota.getSeckillPrice())
                .bind("quotaTotal", quota.getQuotaTotal())
                .bind("limitPerUser", quota.getLimitPerUser())
                .bind("sortNo", quota.getSortNo())
                .bind("status", quota.getStatus().code())
                .bind("bucketCount", quota.getBucketCount())
                .bind("version", quota.getVersion())
                .then()
                .thenReturn(quota);
    }

    @Override
    public Mono<Boolean> update(SkuQuota next, int expectedVersion) {
        String sql = """
                UPDATE seckill_sku
                   SET sku_name = :skuName,
                       origin_price = :originPrice,
                       seckill_price = :seckillPrice,
                       quota_total = :quotaTotal,
                       limit_per_user = :limitPerUser,
                       sort_no = :sortNo,
                       status = :status,
                       version = :version
                 WHERE id = :id AND version = :expectedVersion
                """;
        DatabaseClient.GenericExecuteSpec spec = databaseClient.sql(sql)
                .bind("skuName", next.getSkuName())
                .bind("originPrice", next.getOriginPrice())
                .bind("seckillPrice", next.getSeckillPrice())
                .bind("quotaTotal", next.getQuotaTotal())
                .bind("limitPerUser", next.getLimitPerUser())
                .bind("sortNo", next.getSortNo())
                .bind("status", next.getStatus().code())
                .bind("version", next.getVersion())
                .bind("id", next.getId())
                .bind("expectedVersion", expectedVersion);
        return spec.fetch().rowsUpdated().map(count -> count > 0);
    }

    @Override
    public Mono<Boolean> updateBucketCount(long id, int bucketCount) {
        return databaseClient.sql("UPDATE seckill_sku SET bucket_count = :bucketCount WHERE id = :id")
                .bind("bucketCount", bucketCount)
                .bind("id", id)
                .fetch().rowsUpdated()
                .map(count -> count > 0);
    }

    @Override
    public Mono<SkuQuota> findById(long id) {
        return databaseClient.sql("SELECT " + COLUMNS + " FROM seckill_sku WHERE id = :id")
                .bind("id", id)
                .map((row, meta) -> map(row))
                .one();
    }

    @Override
    public Flux<SkuQuota> findByActivityId(long activityId) {
        return databaseClient.sql("SELECT " + COLUMNS
                        + " FROM seckill_sku WHERE activity_id = :activityId ORDER BY sort_no ASC, id ASC")
                .bind("activityId", activityId)
                .map((row, meta) -> map(row))
                .all();
    }

    @Override
    public Flux<SkuQuota> findEnabledByActivityId(long activityId) {
        return databaseClient.sql("SELECT " + COLUMNS
                        + " FROM seckill_sku WHERE activity_id = :activityId AND status = 1 ORDER BY sort_no ASC, id ASC")
                .bind("activityId", activityId)
                .map((row, meta) -> map(row))
                .all();
    }

    @Override
    public Mono<Boolean> existsByActivityIdAndSkuId(long activityId, long skuId) {
        return databaseClient.sql("SELECT COUNT(1) AS total FROM seckill_sku WHERE activity_id = :activityId AND sku_id = :skuId")
                .bind("activityId", activityId)
                .bind("skuId", skuId)
                .map((row, meta) -> row.get("total", Long.class))
                .one()
                .defaultIfEmpty(0L)
                .map(total -> total > 0);
    }

    private static SkuQuota map(Row row) {
        return SkuQuota.builder()
                .id(row.get("id", Long.class))
                .tenantId(row.get("tenant_id", Long.class))
                .shopId(row.get("shop_id", Long.class))
                .activityId(row.get("activity_id", Long.class))
                .spuId(row.get("spu_id", Long.class))
                .skuId(row.get("sku_id", Long.class))
                .skuName(row.get("sku_name", String.class))
                .currency(row.get("currency", String.class))
                .originPrice(row.get("origin_price", Long.class))
                .seckillPrice(row.get("seckill_price", Long.class))
                .quotaTotal(row.get("quota_total", Integer.class))
                .limitPerUser(row.get("limit_per_user", Integer.class))
                .sortNo(row.get("sort_no", Integer.class))
                .status(SkuQuotaStatus.of(row.get("status", Integer.class)))
                .bucketCount(row.get("bucket_count", Integer.class))
                .version(row.get("version", Integer.class))
                .build();
    }
}
