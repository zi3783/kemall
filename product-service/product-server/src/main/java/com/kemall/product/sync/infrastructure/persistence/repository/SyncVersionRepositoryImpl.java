package com.kemall.product.sync.infrastructure.persistence.repository;

import com.kemall.product.sync.domain.repository.SyncVersionRepository;
import com.kemall.product.sync.infrastructure.persistence.mapper.ProductSyncVersionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Collection;

/**
 * 商品同步版本仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class SyncVersionRepositoryImpl implements SyncVersionRepository {

    private final ProductSyncVersionMapper syncVersionMapper;

    @Override
    public void bump(long tenantId, long shopId, Long spuId) {
        if (spuId != null) {
            syncVersionMapper.bump(tenantId, shopId, spuId);
        }
    }

    @Override
    public void bumpAll(long tenantId, long shopId, Collection<Long> spuIds) {
        if (spuIds != null && !spuIds.isEmpty()) {
            syncVersionMapper.bumpAll(tenantId, shopId, spuIds);
        }
    }

    @Override
    public void bumpByBrand(Long brandId) {
        if (brandId != null) {
            syncVersionMapper.bumpByBrand(brandId);
        }
    }

    @Override
    public void bumpByCategory(Long categoryId) {
        if (categoryId != null) {
            syncVersionMapper.bumpByCategory(categoryId);
        }
    }

    @Override
    public void bumpByAttribute(Long attributeId) {
        if (attributeId != null) {
            syncVersionMapper.bumpByAttribute(attributeId);
        }
    }
}
