package com.kemall.product.specification.domain.repository;

import com.kemall.product.specification.domain.model.SkuSpecification;

import java.util.List;

/**
 * SKU 规格绑定仓储端口。
 */
public interface SkuSpecificationRepository {

    List<SkuSpecification> findBySkuId(long tenantId, long shopId, Long spuId, Long skuId);

    /** 查询整个 SPU 下的绑定记录（供 SKU 列表批量组装）。 */
    List<SkuSpecification> findBySpuId(long tenantId, long shopId, Long spuId);

    long countBySpecificationId(Long specificationId);

    long countBySpecificationValueId(Long specificationValueId);

    void deleteBySkuId(long tenantId, long shopId, Long skuId);

    void insert(SkuSpecification binding);
}
