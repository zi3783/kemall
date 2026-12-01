package com.kemall.product.attribute.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.product.attribute.domain.model.SpuAttributeValue;
import com.kemall.product.attribute.domain.repository.SpuAttributeValueRepository;
import com.kemall.product.attribute.infrastructure.persistence.entity.ProductSpuAttributeValuePO;
import com.kemall.product.attribute.infrastructure.persistence.mapper.ProductSpuAttributeValueMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * SPU 属性值仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class SpuAttributeValueRepositoryImpl implements SpuAttributeValueRepository {

    private final ProductSpuAttributeValueMapper spuAttributeValueMapper;

    @Override
    public List<SpuAttributeValue> findBySpuId(long tenantId, long shopId, Long spuId) {
        return spuAttributeValueMapper.selectList(Wrappers.<ProductSpuAttributeValuePO>lambdaQuery()
                        .eq(ProductSpuAttributeValuePO::getTenantId, tenantId)
                        .eq(ProductSpuAttributeValuePO::getShopId, shopId)
                        .eq(ProductSpuAttributeValuePO::getSpuId, spuId)
                        .orderByAsc(ProductSpuAttributeValuePO::getAttributeId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<SpuAttributeValue> findBySpuIdAndAttributeId(long tenantId, long shopId,
                                                                 Long spuId, Long attributeId) {
        return Optional.ofNullable(spuAttributeValueMapper.selectOne(
                        Wrappers.<ProductSpuAttributeValuePO>lambdaQuery()
                                .eq(ProductSpuAttributeValuePO::getTenantId, tenantId)
                                .eq(ProductSpuAttributeValuePO::getShopId, shopId)
                                .eq(ProductSpuAttributeValuePO::getSpuId, spuId)
                                .eq(ProductSpuAttributeValuePO::getAttributeId, attributeId)))
                .map(this::toDomain);
    }

    @Override
    public void insert(SpuAttributeValue value) {
        ProductSpuAttributeValuePO po = new ProductSpuAttributeValuePO();
        po.setId(value.getId());
        po.setTenantId(value.getTenantId());
        po.setShopId(value.getShopId());
        po.setSpuId(value.getSpuId());
        po.setAttributeId(value.getAttributeId());
        po.setValueJson(value.getValueJson());
        spuAttributeValueMapper.insert(po);
        value.setId(po.getId());
        value.setCreatedAt(po.getCreatedAt());
        value.setUpdatedAt(po.getUpdatedAt());
    }

    @Override
    public void updateValue(Long id, String valueJson) {
        spuAttributeValueMapper.update(null, Wrappers.<ProductSpuAttributeValuePO>lambdaUpdate()
                .eq(ProductSpuAttributeValuePO::getId, id)
                .set(ProductSpuAttributeValuePO::getValueJson, valueJson));
    }

    @Override
    public void deleteById(Long id) {
        spuAttributeValueMapper.deleteById(id);
    }

    @Override
    public void deleteByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        spuAttributeValueMapper.deleteBatchIds(ids);
    }

    private SpuAttributeValue toDomain(ProductSpuAttributeValuePO po) {
        if (po == null) {
            return null;
        }
        return SpuAttributeValue.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .spuId(po.getSpuId())
                .attributeId(po.getAttributeId())
                .valueJson(po.getValueJson())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
