package com.kemall.product.spu.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.product.spu.domain.model.ProductSpu;
import com.kemall.product.spu.domain.repository.SpuRepository;
import com.kemall.product.spu.infrastructure.persistence.entity.ProductSpuPO;
import com.kemall.product.spu.infrastructure.persistence.mapper.ProductSpuMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * SPU 仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class SpuRepositoryImpl implements SpuRepository {

    private final ProductSpuMapper spuMapper;

    @Override
    public Optional<ProductSpu> findByIdInScope(long tenantId, long shopId, Long id) {
        return Optional.ofNullable(spuMapper.selectOne(Wrappers.<ProductSpuPO>lambdaQuery()
                        .eq(ProductSpuPO::getId, id)
                        .eq(ProductSpuPO::getTenantId, tenantId)
                        .eq(ProductSpuPO::getShopId, shopId)))
                .map(this::toDomain);
    }

    @Override
    public List<ProductSpu> findPage(long tenantId, long shopId, String keyword, Integer status, Long brandId,
                                     Collection<Long> spuIds, long offset, int size) {
        return spuMapper.selectList(buildQuery(tenantId, shopId, keyword, status, brandId, spuIds)
                        .orderByDesc(ProductSpuPO::getUpdatedAt)
                        .orderByDesc(ProductSpuPO::getId)
                        .last("LIMIT " + Math.max(0, (int) offset) + ", " + size))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long count(long tenantId, long shopId, String keyword, Integer status, Long brandId,
                      Collection<Long> spuIds) {
        Long total = spuMapper.selectCount(buildQuery(tenantId, shopId, keyword, status, brandId, spuIds));
        return total == null ? 0L : total;
    }

    private com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<ProductSpuPO> buildQuery(
            long tenantId, long shopId, String keyword, Integer status, Long brandId, Collection<Long> spuIds) {
        var query = Wrappers.<ProductSpuPO>lambdaQuery()
                .eq(ProductSpuPO::getTenantId, tenantId)
                .eq(ProductSpuPO::getShopId, shopId)
                .eq(status != null, ProductSpuPO::getProductStatus, status)
                .eq(brandId != null, ProductSpuPO::getBrandId, brandId)
                .in(spuIds != null, ProductSpuPO::getId, spuIds);
        if (StringUtils.hasText(keyword)) {
            String trimmed = keyword.trim();
            query.and(wrapper -> wrapper.like(ProductSpuPO::getSpuName, trimmed)
                    .or()
                    .like(ProductSpuPO::getSpuCode, trimmed));
        }
        return query;
    }

    @Override
    public boolean existsByCode(long tenantId, long shopId, String spuCode, Long excludeId) {
        Long total = spuMapper.selectCount(Wrappers.<ProductSpuPO>lambdaQuery()
                .eq(ProductSpuPO::getTenantId, tenantId)
                .eq(ProductSpuPO::getShopId, shopId)
                .eq(ProductSpuPO::getSpuCode, spuCode)
                .ne(excludeId != null, ProductSpuPO::getId, excludeId));
        return total != null && total > 0;
    }

    @Override
    public void insert(ProductSpu spu) {
        ProductSpuPO po = new ProductSpuPO();
        po.setId(spu.getId() == null ? IdWorker.getId() : spu.getId());
        po.setTenantId(spu.getTenantId());
        po.setShopId(spu.getShopId());
        po.setSpuCode(spu.getSpuCode());
        po.setSpuName(spu.getSpuName());
        po.setSubtitle(spu.getSubtitle());
        po.setBrandId(spu.getBrandId());
        po.setMainImage(spu.getMainImage());
        po.setDescription(spu.getDescription());
        po.setDetailContent(spu.getDetailContent());
        po.setProductStatus(spu.getProductStatus());
        po.setVersion(spu.getVersion() == null ? 0 : spu.getVersion());
        po.setPublishedAt(spu.getPublishedAt());
        po.setDeleted(0);
        spuMapper.insert(po);
        spu.setId(po.getId());
        spu.setCreatedAt(po.getCreatedAt());
        spu.setUpdatedAt(po.getUpdatedAt());
    }

    @Override
    public int updateBasic(ProductSpu spu, int expectedVersion) {
        return spuMapper.update(null, Wrappers.<ProductSpuPO>lambdaUpdate()
                .eq(ProductSpuPO::getId, spu.getId())
                .eq(ProductSpuPO::getTenantId, spu.getTenantId())
                .eq(ProductSpuPO::getShopId, spu.getShopId())
                .eq(ProductSpuPO::getVersion, expectedVersion)
                .set(ProductSpuPO::getSpuName, spu.getSpuName())
                .set(ProductSpuPO::getSubtitle, spu.getSubtitle())
                .set(ProductSpuPO::getBrandId, spu.getBrandId())
                .set(ProductSpuPO::getDescription, spu.getDescription())
                .set(ProductSpuPO::getDetailContent, spu.getDetailContent())
                .set(ProductSpuPO::getVersion, expectedVersion + 1));
    }

    @Override
    public void updateStatus(Long id, int status, LocalDateTime publishedAt) {
        spuMapper.update(null, Wrappers.<ProductSpuPO>lambdaUpdate()
                .eq(ProductSpuPO::getId, id)
                .set(ProductSpuPO::getProductStatus, status)
                .set(publishedAt != null, ProductSpuPO::getPublishedAt, publishedAt)
                .setSql("version = version + 1"));
    }

    @Override
    public void softDelete(Long id) {
        spuMapper.deleteById(id);
    }

    private ProductSpu toDomain(ProductSpuPO po) {
        if (po == null) {
            return null;
        }
        return ProductSpu.builder()
                .id(po.getId())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .spuCode(po.getSpuCode())
                .spuName(po.getSpuName())
                .subtitle(po.getSubtitle())
                .brandId(po.getBrandId())
                .mainImage(po.getMainImage())
                .description(po.getDescription())
                .detailContent(po.getDetailContent())
                .productStatus(po.getProductStatus())
                .version(po.getVersion())
                .publishedAt(po.getPublishedAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
