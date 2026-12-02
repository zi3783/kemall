package com.kemall.product.query.application.support;

import com.kemall.product.query.domain.exception.QueryBusinessException;
import com.kemall.product.query.domain.exception.QueryErrorCode;

import java.util.Map;

/**
 * SPU 列表排序解析：白名单校验，禁止把未校验字段带入 SQL。
 */
public final class SpuSortResolver {

    public static final String FIELD_UPDATED_AT = "updatedAt";

    public static final String FIELD_CREATED_AT = "createdAt";

    public static final String FIELD_PUBLISHED_AT = "publishedAt";

    private SpuSortResolver() {
    }

    /**
     * 解析排序参数。
     *
     * @param sortBy  排序字段，允许 updatedAt/createdAt/publishedAt（兼容下划线写法），空默认 updatedAt
     * @param sortDir 排序方向 asc/desc，空默认 desc
     */
    public static SortSpec resolve(String sortBy, String sortDir) {
        String field = resolveField(sortBy);
        boolean ascending = resolveAscending(sortDir);
        return new SortSpec(field, ascending);
    }

    private static String resolveField(String sortBy) {
        if (sortBy == null || sortBy.isBlank()) {
            return FIELD_UPDATED_AT;
        }
        String normalized = sortBy.trim();
        return switch (normalized) {
            case FIELD_UPDATED_AT, "updated_at" -> FIELD_UPDATED_AT;
            case FIELD_CREATED_AT, "created_at" -> FIELD_CREATED_AT;
            case FIELD_PUBLISHED_AT, "published_at" -> FIELD_PUBLISHED_AT;
            default -> throw new QueryBusinessException(QueryErrorCode.SORT_FIELD_INVALID,
                    Map.of("sortBy", sortBy));
        };
    }

    private static boolean resolveAscending(String sortDir) {
        if (sortDir == null || sortDir.isBlank()) {
            return false;
        }
        String normalized = sortDir.trim();
        if ("asc".equalsIgnoreCase(normalized)) {
            return true;
        }
        if ("desc".equalsIgnoreCase(normalized)) {
            return false;
        }
        throw new QueryBusinessException(QueryErrorCode.SORT_FIELD_INVALID,
                Map.of("sortDir", sortDir));
    }

    /** 已校验的排序结果。 */
    public record SortSpec(String field, boolean ascending) {
    }
}
