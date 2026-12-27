package com.kemall.product.spu.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.product.spu.domain.model.SpuCategoryLink;
import com.kemall.product.spu.domain.repository.SpuCategoryRepository;
import com.kemall.product.spu.infrastructure.persistence.entity.ProductSpuCategoryPO;
import com.kemall.product.spu.infrastructure.persistence.mapper.ProductSpuCategoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * SPU 分类关联仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class SpuCategoryRepositoryImpl implements SpuCategoryRepository {

    private final ProductSpuCategoryMapper spuCategoryMapper;

    @Override
    public List<SpuCategoryLink> findBySpuId(long tenantId, long shopId, Long spuId) {
        return spuCategoryMapper.selectList(Wrappers.<ProductSpuCategoryPO>lambdaQuery()
                        .eq(ProductSpuCategoryPO::getTenantId, tenantId)
                        .eq(ProductSpuCategoryPO::getShopId, shopId)
                        .eq(ProductSpuCategoryPO::getSpuId, spuId)
                        .orderByAsc(ProductSpuCategoryPO::getCategoryType)
                        .orderByAsc(ProductSpuCategoryPO::getSortNo)
                        .orderByAsc(ProductSpuCategoryPO::getId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<SpuCategoryLink> findBySpuIdsGlobal(Collection<Long> spuIds) {
        if (spuIds == null || spuIds.isEmpty()) {
            return List.of();
        }
        return spuCategoryMapper.selectList(Wrappers.<ProductSpuCategoryPO>lambdaQuery()
                        .in(ProductSpuCategoryPO::getSpuId, spuIds)
                        .orderByAsc(ProductSpuCategoryPO::getSpuId)
                        .orderByAsc(ProductSpuCategoryPO::getCategoryType)
                        .orderByAsc(ProductSpuCategoryPO::getSortNo)
                        .orderByAsc(ProductSpuCategoryPO::getId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<Long> findSpuIdsByCategory(long tenantId, long shopId, Long categoryId) {
        return spuCategoryMapper.selectList(Wrappers.<ProductSpuCategoryPO>lambdaQuery()
                        .select(ProductSpuCategoryPO::getSpuId)
                        .eq(ProductSpuCategoryPO::getTenantId, tenantId)
                        .eq(ProductSpuCategoryPO::getShopId, shopId)
                        .eq(ProductSpuCategoryPO::getCategoryId, categoryId))
                .stream()
                .map(ProductSpuCategoryPO::getSpuId)
                .distinct()
                .toList();
    }

    @Override
    public List<Long> findSpuIdsByCategoryGlobal(Long categoryId) {
        return spuCategoryMapper.selectList(Wrappers.<ProductSpuCategoryPO>lambdaQuery()
                        .select(ProductSpuCategoryPO::getSpuId)
                        .eq(ProductSpuCategoryPO::getCategoryId, categoryId))
                .stream()
                .map(ProductSpuCategoryPO::getSpuId)
                .distinct()
                .toList();
    }

    @Override
    public void deleteBySpuId(long tenantId, long shopId, Long spuId) {
        spuCategoryMapper.delete(Wrappers.<ProductSpuCategoryPO>lambdaQuery()
                .eq(ProductSpuCategoryPO::getTenantId, tenantId)
                .eq(ProductSpuCategoryPO::getShopId, shopId)
                .eq(ProductSpuCategoryPO::getSpuId, spuId));
    }

    @Override
    public void deleteBySpuIdAndCategoryId(Long spuId, Long categoryId) {
        spuCategoryMapper.delete(Wrappers.<ProductSpuCategoryPO>lambdaQuery()
                .eq(ProductSpuCategoryPO::getSpuId, spuId)
                .eq(ProductSpuCategoryPO::getCategoryId, categoryId));
    }

    @Override
    public void insert(SpuCategoryLink link) {
        ProductSpuCategoryPO po = new ProductSpuCategoryPO();
        po.setId(link.getId() == null ? IdWorker.getId() : link.getId());
        po.setSpuId(link.getSpuId());
        po.setCategoryId(link.getCategoryId());
        po.setCategoryType(link.getCategoryType());
        po.setTenantId(link.getTenantId());
        po.setShopId(link.getShopId());
        po.setSortNo(link.getSortNo() == null ? 0 : link.getSortNo());
        po.setCreatedAt(LocalDateTime.now());
        spuCategoryMapper.insert(po);
        link.setId(po.getId());
        link.setCreatedAt(po.getCreatedAt());
    }

    @Override
    public void updateSortNo(Long spuId, Long categoryId, Integer sortNo) {
        spuCategoryMapper.update(null, Wrappers.<ProductSpuCategoryPO>lambdaUpdate()
                .eq(ProductSpuCategoryPO::getSpuId, spuId)
                .eq(ProductSpuCategoryPO::getCategoryId, categoryId)
                .set(ProductSpuCategoryPO::getSortNo, sortNo));
    }

    private SpuCategoryLink toDomain(ProductSpuCategoryPO po) {
        if (po == null) {
            return null;
        }
        return SpuCategoryLink.builder()
                .id(po.getId())
                .spuId(po.getSpuId())
                .categoryId(po.getCategoryId())
                .categoryType(po.getCategoryType())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .sortNo(po.getSortNo())
                .createdAt(po.getCreatedAt())
                .build();
    }
}
