package com.kemall.product.specification.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.product.specification.domain.model.SkuSpecification;
import com.kemall.product.specification.domain.repository.SkuSpecificationRepository;
import com.kemall.product.specification.infrastructure.persistence.entity.ProductSkuSpecificationPO;
import com.kemall.product.specification.infrastructure.persistence.mapper.ProductSkuSpecificationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * SKU 规格绑定仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class SkuSpecificationRepositoryImpl implements SkuSpecificationRepository {

    private final ProductSkuSpecificationMapper skuSpecificationMapper;

    @Override
    public List<SkuSpecification> findBySkuId(long tenantId, long shopId, Long spuId, Long skuId) {
        return skuSpecificationMapper.selectList(Wrappers.<ProductSkuSpecificationPO>lambdaQuery()
                        .eq(ProductSkuSpecificationPO::getTenantId, tenantId)
                        .eq(ProductSkuSpecificationPO::getShopId, shopId)
                        .eq(ProductSkuSpecificationPO::getSpuId, spuId)
                        .eq(ProductSkuSpecificationPO::getSkuId, skuId)
                        .orderByAsc(ProductSkuSpecificationPO::getSpecificationId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<SkuSpecification> findBySpuId(long tenantId, long shopId, Long spuId) {
        return skuSpecificationMapper.selectList(Wrappers.<ProductSkuSpecificationPO>lambdaQuery()
                        .eq(ProductSkuSpecificationPO::getTenantId, tenantId)
                        .eq(ProductSkuSpecificationPO::getShopId, shopId)
                        .eq(ProductSkuSpecificationPO::getSpuId, spuId)
                        .orderByAsc(ProductSkuSpecificationPO::getSpecificationId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long countBySpecificationId(Long specificationId) {
        Long total = skuSpecificationMapper.selectCount(Wrappers.<ProductSkuSpecificationPO>lambdaQuery()
                .eq(ProductSkuSpecificationPO::getSpecificationId, specificationId));
        return total == null ? 0L : total;
    }

    @Override
    public long countBySpecificationValueId(Long specificationValueId) {
        Long total = skuSpecificationMapper.selectCount(Wrappers.<ProductSkuSpecificationPO>lambdaQuery()
                .eq(ProductSkuSpecificationPO::getSpecificationValueId, specificationValueId));
        return total == null ? 0L : total;
    }

    @Override
    public void deleteBySkuId(long tenantId, long shopId, Long skuId) {
        skuSpecificationMapper.delete(Wrappers.<ProductSkuSpecificationPO>lambdaQuery()
                .eq(ProductSkuSpecificationPO::getTenantId, tenantId)
                .eq(ProductSkuSpecificationPO::getShopId, shopId)
                .eq(ProductSkuSpecificationPO::getSkuId, skuId));
    }

    @Override
    public void insert(SkuSpecification binding) {
        ProductSkuSpecificationPO po = new ProductSkuSpecificationPO();
        po.setId(binding.getId() == null ? IdWorker.getId() : binding.getId());
        po.setTenantId(binding.getTenantId());
        po.setShopId(binding.getShopId());
        po.setSpuId(binding.getSpuId());
        po.setSkuId(binding.getSkuId());
        po.setSpecificationId(binding.getSpecificationId());
        po.setSpecificationValueId(binding.getSpecificationValueId());
        po.setCreatedAt(LocalDateTime.now());
        skuSpecificationMapper.insert(po);
        binding.setId(po.getId());
        binding.setCreatedAt(po.getCreatedAt());
    }

    private SkuSpecification toDomain(ProductSkuSpecificationPO po) {
        if (po == null) {
            return null;
        }
        return SkuSpecification.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .spuId(po.getSpuId())
                .skuId(po.getSkuId())
                .specificationId(po.getSpecificationId())
                .specificationValueId(po.getSpecificationValueId())
                .createdAt(po.getCreatedAt())
                .build();
    }
}
