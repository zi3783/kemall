package com.kemall.seckill.infrastructure.persistence;

import org.springframework.r2dbc.core.DatabaseClient;

/**
 * R2DBC 绑定小工具：区分 null 与非 null，避免 {@code bind(name, null)} 抛参数异常。
 */
public final class R2dbcBinder {

    private R2dbcBinder() {
    }

    public static DatabaseClient.GenericExecuteSpec bindNullable(DatabaseClient.GenericExecuteSpec spec,
                                                                 String name, Object value, Class<?> type) {
        if (value == null) {
            return spec.bindNull(name, type);
        }
        return spec.bind(name, value);
    }
}
