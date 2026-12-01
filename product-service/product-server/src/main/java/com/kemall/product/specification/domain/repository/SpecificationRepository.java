package com.kemall.product.specification.domain.repository;

import com.kemall.product.specification.domain.model.Specification;

import java.util.List;
import java.util.Optional;

/**
 * 规格维度仓储端口。
 */
public interface SpecificationRepository {

    List<Specification> findBySpuId(long tenantId, long shopId, Long spuId);

    Optional<Specification> findByIdInScope(long tenantId, long shopId, Long spuId, Long id);

    boolean existsByCode(long tenantId, long shopId, Long spuId, String specCode, Long excludeId);

    boolean existsByName(long tenantId, long shopId, Long spuId, String specName, Long excludeId);

    void insert(Specification specification);

    void updateBasic(Long id, String specName, Integer sortNo);

    void updateSortNo(Long id, Integer sortNo);

    void deleteById(Long id);
}
