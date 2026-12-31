package com.kemall.seckill.activity.infrastructure.persistence;

import com.kemall.seckill.activity.domain.model.ActivityStatus;
import com.kemall.seckill.activity.domain.model.SeckillActivity;
import com.kemall.seckill.activity.domain.repository.SeckillActivityRepository;
import com.kemall.seckill.infrastructure.persistence.R2dbcBinder;
import io.r2dbc.spi.Row;
import lombok.RequiredArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;

/**
 * 秒杀活动仓储实现（R2DBC，全部非阻塞）。
 */
@Repository
@RequiredArgsConstructor
public class SeckillActivityRepositoryImpl implements SeckillActivityRepository {

    private static final String COLUMNS = "id, tenant_id, shop_id, activity_no, activity_name, currency, "
            + "start_at, end_at, preheat_at, status, description, version, published_at, created_at, updated_at";

    private final DatabaseClient databaseClient;

    @Override
    public Mono<SeckillActivity> insert(SeckillActivity activity) {
        String sql = """
                INSERT INTO seckill_activity (id, tenant_id, shop_id, activity_no, activity_name, currency,
                    start_at, end_at, preheat_at, status, description, version, published_at)
                VALUES (:id, :tenantId, :shopId, :activityNo, :activityName, :currency,
                    :startAt, :endAt, :preheatAt, :status, :description, :version, :publishedAt)
                """;
        DatabaseClient.GenericExecuteSpec spec = databaseClient.sql(sql)
                .bind("id", activity.getId())
                .bind("tenantId", activity.getTenantId())
                .bind("shopId", activity.getShopId())
                .bind("activityNo", activity.getActivityNo())
                .bind("activityName", activity.getActivityName())
                .bind("currency", activity.getCurrency())
                .bind("startAt", activity.getStartAt())
                .bind("endAt", activity.getEndAt())
                .bind("status", activity.getStatus().code())
                .bind("version", activity.getVersion());
        spec = R2dbcBinder.bindNullable(spec, "preheatAt", activity.getPreheatAt(), LocalDateTime.class);
        spec = R2dbcBinder.bindNullable(spec, "description", activity.getDescription(), String.class);
        spec = R2dbcBinder.bindNullable(spec, "publishedAt", activity.getPublishedAt(), LocalDateTime.class);
        return spec.then().thenReturn(activity);
    }

    @Override
    public Mono<Boolean> update(SeckillActivity next, int expectedVersion) {
        String sql = """
                UPDATE seckill_activity
                   SET activity_name = :activityName,
                       currency = :currency,
                       start_at = :startAt,
                       end_at = :endAt,
                       preheat_at = :preheatAt,
                       status = :status,
                       description = :description,
                       published_at = :publishedAt,
                       version = :version
                 WHERE id = :id AND version = :expectedVersion
                """;
        DatabaseClient.GenericExecuteSpec spec = databaseClient.sql(sql)
                .bind("activityName", next.getActivityName())
                .bind("currency", next.getCurrency())
                .bind("startAt", next.getStartAt())
                .bind("endAt", next.getEndAt())
                .bind("status", next.getStatus().code())
                .bind("version", next.getVersion())
                .bind("id", next.getId())
                .bind("expectedVersion", expectedVersion);
        spec = R2dbcBinder.bindNullable(spec, "preheatAt", next.getPreheatAt(), LocalDateTime.class);
        spec = R2dbcBinder.bindNullable(spec, "description", next.getDescription(), String.class);
        spec = R2dbcBinder.bindNullable(spec, "publishedAt", next.getPublishedAt(), LocalDateTime.class);
        return spec.fetch().rowsUpdated().map(count -> count > 0);
    }

    @Override
    public Mono<SeckillActivity> findById(long id) {
        return databaseClient.sql("SELECT " + COLUMNS + " FROM seckill_activity WHERE id = :id")
                .bind("id", id)
                .map((row, meta) -> map(row))
                .one();
    }

    @Override
    public Flux<SeckillActivity> findPage(long tenantId, long shopId, Integer status, long offset, long limit) {
        StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + " FROM seckill_activity WHERE tenant_id = :tenantId");
        appendScope(sql, shopId, status);
        sql.append(" ORDER BY start_at DESC, id DESC LIMIT :limit OFFSET :offset");
        DatabaseClient.GenericExecuteSpec spec = databaseClient.sql(sql.toString())
                .bind("tenantId", tenantId)
                .bind("limit", limit)
                .bind("offset", offset);
        spec = bindScope(spec, shopId, status);
        return spec.map((row, meta) -> map(row)).all();
    }

    @Override
    public Mono<Long> count(long tenantId, long shopId, Integer status) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(1) AS total FROM seckill_activity WHERE tenant_id = :tenantId");
        appendScope(sql, shopId, status);
        DatabaseClient.GenericExecuteSpec spec = databaseClient.sql(sql.toString()).bind("tenantId", tenantId);
        spec = bindScope(spec, shopId, status);
        return spec.map((row, meta) -> row.get("total", Long.class)).one().defaultIfEmpty(0L);
    }

    private static void appendScope(StringBuilder sql, long shopId, Integer status) {
        if (shopId > 0) {
            sql.append(" AND shop_id = :shopId");
        }
        if (status != null) {
            sql.append(" AND status = :status");
        }
    }

    private static DatabaseClient.GenericExecuteSpec bindScope(DatabaseClient.GenericExecuteSpec spec,
                                                               long shopId, Integer status) {
        DatabaseClient.GenericExecuteSpec result = spec;
        if (shopId > 0) {
            result = result.bind("shopId", shopId);
        }
        if (status != null) {
            result = result.bind("status", status);
        }
        return result;
    }

    private static SeckillActivity map(Row row) {
        return SeckillActivity.builder()
                .id(row.get("id", Long.class))
                .tenantId(row.get("tenant_id", Long.class))
                .shopId(row.get("shop_id", Long.class))
                .activityNo(row.get("activity_no", String.class))
                .activityName(row.get("activity_name", String.class))
                .currency(row.get("currency", String.class))
                .startAt(row.get("start_at", LocalDateTime.class))
                .endAt(row.get("end_at", LocalDateTime.class))
                .preheatAt(row.get("preheat_at", LocalDateTime.class))
                .status(ActivityStatus.of(row.get("status", Integer.class)))
                .description(row.get("description", String.class))
                .version(row.get("version", Integer.class))
                .publishedAt(row.get("published_at", LocalDateTime.class))
                .createdAt(row.get("created_at", LocalDateTime.class))
                .updatedAt(row.get("updated_at", LocalDateTime.class))
                .build();
    }
}
