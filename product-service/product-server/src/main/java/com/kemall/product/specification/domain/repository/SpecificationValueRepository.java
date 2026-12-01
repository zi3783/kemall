package com.kemall.product.specification.domain.repository;

import com.kemall.product.specification.domain.model.SpecificationValue;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 规格值仓储端口。
 */
public interface SpecificationValueRepository {

    List<SpecificationValue> findBySpecificationId(Long specificationId);

    List<SpecificationValue> findBySpecificationIds(Collection<Long> specificationIds);

    Optional<SpecificationValue> findByIdInScope(long tenantId, long shopId, Long spuId, Long id);

    boolean existsByCode(Long specificationId, String valueCode, Long excludeId);

    boolean existsByName(Long specificationId, String valueName, Long excludeId);

    long countBySpecificationId(Long specificationId);

    void insert(SpecificationValue value);

    void updateBasic(Long id, String valueName, Integer sortNo);

    void updateSortNo(Long id, Integer sortNo);

    void deleteById(Long id);

    void deleteBySpecificationId(Long specificationId);
}
