package com.kemall.product.attribute.domain.repository;

import com.kemall.product.attribute.domain.model.SpuAttributeValue;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * SPU 属性值仓储端口。
 */
public interface SpuAttributeValueRepository {

    List<SpuAttributeValue> findBySpuId(long tenantId, long shopId, Long spuId);

    Optional<SpuAttributeValue> findBySpuIdAndAttributeId(long tenantId, long shopId,
                                                          Long spuId, Long attributeId);

    void insert(SpuAttributeValue value);

    void updateValue(Long id, String valueJson);

    void deleteById(Long id);

    void deleteByIds(Collection<Long> ids);
}
