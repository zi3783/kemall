package com.kemall.product.specification.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.product.specification.domain.model.Specification;
import com.kemall.product.specification.domain.repository.SpecificationRepository;
import com.kemall.product.specification.infrastructure.persistence.entity.ProductSpecificationPO;
import com.kemall.product.specification.infrastructure.persistence.mapper.ProductSpecificationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 规格维度仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class SpecificationRepositoryImpl implements SpecificationRepository {

    private final ProductSpecificationMapper specificationMapper;

    @Override
    public List<Specification> findBySpuId(long tenantId, long shopId, Long spuId) {
        return specificationMapper.selectList(Wrappers.<ProductSpecificationPO>lambdaQuery()
                        .eq(ProductSpecificationPO::getTenantId, tenantId)
                        .eq(ProductSpecificationPO::getShopId, shopId)
                        .eq(ProductSpecificationPO::getSpuId, spuId)
                        .orderByAsc(ProductSpecificationPO::getSortNo)
                        .orderByAsc(ProductSpecificationPO::getId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<Specification> findByIdInScope(long tenantId, long shopId, Long spuId, Long id) {
        return Optional.ofNullable(specificationMapper.selectOne(
                        Wrappers.<ProductSpecificationPO>lambdaQuery()
                                .eq(ProductSpecificationPO::getId, id)
                                .eq(ProductSpecificationPO::getTenantId, tenantId)
                                .eq(ProductSpecificationPO::getShopId, shopId)
                                .eq(ProductSpecificationPO::getSpuId, spuId)))
                .map(this::toDomain);
    }

    @Override
    public boolean existsByCode(long tenantId, long shopId, Long spuId, String specCode, Long excludeId) {
        Long total = specificationMapper.selectCount(Wrappers.<ProductSpecificationPO>lambdaQuery()
                .eq(ProductSpecificationPO::getTenantId, tenantId)
                .eq(ProductSpecificationPO::getShopId, shopId)
                .eq(ProductSpecificationPO::getSpuId, spuId)
                .eq(ProductSpecificationPO::getSpecCode, specCode)
                .ne(excludeId != null, ProductSpecificationPO::getId, excludeId));
        return total != null && total > 0;
    }

    @Override
    public boolean existsByName(long tenantId, long shopId, Long spuId, String specName, Long excludeId) {
        Long total = specificationMapper.selectCount(Wrappers.<ProductSpecificationPO>lambdaQuery()
                .eq(ProductSpecificationPO::getTenantId, tenantId)
                .eq(ProductSpecificationPO::getShopId, shopId)
                .eq(ProductSpecificationPO::getSpuId, spuId)
                .eq(ProductSpecificationPO::getSpecName, specName)
                .ne(excludeId != null, ProductSpecificationPO::getId, excludeId));
        return total != null && total > 0;
    }

    @Override
    public void insert(Specification specification) {
        ProductSpecificationPO po = new ProductSpecificationPO();
        po.setId(specification.getId() == null ? IdWorker.getId() : specification.getId());
        po.setTenantId(specification.getTenantId());
        po.setShopId(specification.getShopId());
        po.setSpuId(specification.getSpuId());
        po.setSpecCode(specification.getSpecCode());
        po.setSpecName(specification.getSpecName());
        po.setSortNo(specification.getSortNo());
        po.setCreatedAt(LocalDateTime.now());
        specificationMapper.insert(po);
        specification.setId(po.getId());
        specification.setCreatedAt(po.getCreatedAt());
    }

    @Override
    public void updateBasic(Long id, String specName, Integer sortNo) {
        specificationMapper.update(null, Wrappers.<ProductSpecificationPO>lambdaUpdate()
                .eq(ProductSpecificationPO::getId, id)
                .set(ProductSpecificationPO::getSpecName, specName)
                .set(ProductSpecificationPO::getSortNo, sortNo));
    }

    @Override
    public void updateSortNo(Long id, Integer sortNo) {
        specificationMapper.update(null, Wrappers.<ProductSpecificationPO>lambdaUpdate()
                .eq(ProductSpecificationPO::getId, id)
                .set(ProductSpecificationPO::getSortNo, sortNo));
    }

    @Override
    public void deleteById(Long id) {
        specificationMapper.deleteById(id);
    }

    private Specification toDomain(ProductSpecificationPO po) {
        if (po == null) {
            return null;
        }
        return Specification.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .spuId(po.getSpuId())
                .specCode(po.getSpecCode())
                .specName(po.getSpecName())
                .sortNo(po.getSortNo())
                .createdAt(po.getCreatedAt())
                .build();
    }
}
