package com.kemall.product.specification.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.product.specification.domain.model.SpecificationValue;
import com.kemall.product.specification.domain.repository.SpecificationValueRepository;
import com.kemall.product.specification.infrastructure.persistence.entity.ProductSpecificationValuePO;
import com.kemall.product.specification.infrastructure.persistence.mapper.ProductSpecificationValueMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 规格值仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class SpecificationValueRepositoryImpl implements SpecificationValueRepository {

    private final ProductSpecificationValueMapper specificationValueMapper;

    @Override
    public List<SpecificationValue> findBySpecificationId(Long specificationId) {
        return specificationValueMapper.selectList(Wrappers.<ProductSpecificationValuePO>lambdaQuery()
                        .eq(ProductSpecificationValuePO::getSpecificationId, specificationId)
                        .orderByAsc(ProductSpecificationValuePO::getSortNo)
                        .orderByAsc(ProductSpecificationValuePO::getId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<SpecificationValue> findBySpecificationIds(Collection<Long> specificationIds) {
        if (specificationIds == null || specificationIds.isEmpty()) {
            return List.of();
        }
        return specificationValueMapper.selectList(Wrappers.<ProductSpecificationValuePO>lambdaQuery()
                        .in(ProductSpecificationValuePO::getSpecificationId, specificationIds)
                        .orderByAsc(ProductSpecificationValuePO::getSortNo)
                        .orderByAsc(ProductSpecificationValuePO::getId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<SpecificationValue> findByIdInScope(long tenantId, long shopId, Long spuId, Long id) {
        return Optional.ofNullable(specificationValueMapper.selectOne(
                        Wrappers.<ProductSpecificationValuePO>lambdaQuery()
                                .eq(ProductSpecificationValuePO::getId, id)
                                .eq(ProductSpecificationValuePO::getTenantId, tenantId)
                                .eq(ProductSpecificationValuePO::getShopId, shopId)
                                .eq(ProductSpecificationValuePO::getSpuId, spuId)))
                .map(this::toDomain);
    }

    @Override
    public boolean existsByCode(Long specificationId, String valueCode, Long excludeId) {
        Long total = specificationValueMapper.selectCount(Wrappers.<ProductSpecificationValuePO>lambdaQuery()
                .eq(ProductSpecificationValuePO::getSpecificationId, specificationId)
                .eq(ProductSpecificationValuePO::getValueCode, valueCode)
                .ne(excludeId != null, ProductSpecificationValuePO::getId, excludeId));
        return total != null && total > 0;
    }

    @Override
    public boolean existsByName(Long specificationId, String valueName, Long excludeId) {
        Long total = specificationValueMapper.selectCount(Wrappers.<ProductSpecificationValuePO>lambdaQuery()
                .eq(ProductSpecificationValuePO::getSpecificationId, specificationId)
                .eq(ProductSpecificationValuePO::getValueName, valueName)
                .ne(excludeId != null, ProductSpecificationValuePO::getId, excludeId));
        return total != null && total > 0;
    }

    @Override
    public long countBySpecificationId(Long specificationId) {
        Long total = specificationValueMapper.selectCount(Wrappers.<ProductSpecificationValuePO>lambdaQuery()
                .eq(ProductSpecificationValuePO::getSpecificationId, specificationId));
        return total == null ? 0L : total;
    }

    @Override
    public void insert(SpecificationValue value) {
        ProductSpecificationValuePO po = new ProductSpecificationValuePO();
        po.setId(value.getId() == null ? IdWorker.getId() : value.getId());
        po.setTenantId(value.getTenantId());
        po.setShopId(value.getShopId());
        po.setSpuId(value.getSpuId());
        po.setSpecificationId(value.getSpecificationId());
        po.setValueCode(value.getValueCode());
        po.setValueName(value.getValueName());
        po.setSortNo(value.getSortNo());
        po.setCreatedAt(LocalDateTime.now());
        specificationValueMapper.insert(po);
        value.setId(po.getId());
        value.setCreatedAt(po.getCreatedAt());
    }

    @Override
    public void updateBasic(Long id, String valueName, Integer sortNo) {
        specificationValueMapper.update(null, Wrappers.<ProductSpecificationValuePO>lambdaUpdate()
                .eq(ProductSpecificationValuePO::getId, id)
                .set(ProductSpecificationValuePO::getValueName, valueName)
                .set(ProductSpecificationValuePO::getSortNo, sortNo));
    }

    @Override
    public void updateSortNo(Long id, Integer sortNo) {
        specificationValueMapper.update(null, Wrappers.<ProductSpecificationValuePO>lambdaUpdate()
                .eq(ProductSpecificationValuePO::getId, id)
                .set(ProductSpecificationValuePO::getSortNo, sortNo));
    }

    @Override
    public void deleteById(Long id) {
        specificationValueMapper.deleteById(id);
    }

    @Override
    public void deleteBySpecificationId(Long specificationId) {
        specificationValueMapper.delete(Wrappers.<ProductSpecificationValuePO>lambdaQuery()
                .eq(ProductSpecificationValuePO::getSpecificationId, specificationId));
    }

    private SpecificationValue toDomain(ProductSpecificationValuePO po) {
        if (po == null) {
            return null;
        }
        return SpecificationValue.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .spuId(po.getSpuId())
                .specificationId(po.getSpecificationId())
                .valueCode(po.getValueCode())
                .valueName(po.getValueName())
                .sortNo(po.getSortNo())
                .createdAt(po.getCreatedAt())
                .build();
    }
}
