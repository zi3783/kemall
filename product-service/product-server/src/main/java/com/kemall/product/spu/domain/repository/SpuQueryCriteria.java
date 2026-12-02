package com.kemall.product.spu.domain.repository;

import java.time.LocalDateTime;
import java.util.Collection;

/**
 * SPU 查询条件。
 *
 * <p>{@code tenantId}/{@code shopId} 非空时强制按该作用域过滤（商家查询）；
 * 平台查询传 {@code null} 表示不限租户/店铺。</p>
 */
public record SpuQueryCriteria(
        Long tenantId,
        Long shopId,
        String keyword,
        Integer status,
        Long brandId,
        Collection<Long> spuIds,
        LocalDateTime createdFrom,
        LocalDateTime createdTo,
        LocalDateTime updatedFrom,
        LocalDateTime updatedTo,
        String sortBy,
        boolean ascending) {
}
