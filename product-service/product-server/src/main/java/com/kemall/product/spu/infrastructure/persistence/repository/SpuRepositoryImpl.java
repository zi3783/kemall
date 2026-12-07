package com.kemall.product.spu.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.product.spu.domain.model.ProductSpu;
import com.kemall.product.spu.domain.repository.SpuQueryCriteria;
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
    public Optional<ProductSpu> findByIdGlobal(Long id) {
        return Optional.ofNullable(spuMapper.selectById(id)).map(this::toDomain);
    }

    @Override
    public List<ProductSpu> findByIdsGlobal(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return spuMapper.selectBatchIds(ids).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<ProductSpu> findPage(SpuQueryCriteria criteria, long offset, int size) {
        LambdaQueryWrapper<ProductSpuPO> query = buildQuery(criteria);
        applyOrder(query, criteria.sortBy(), criteria.ascending());
        return spuMapper.selectList(query.last("LIMIT " + Math.max(0, (int) offset) + ", " + size))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long count(SpuQueryCriteria criteria) {
        Long total = spuMapper.selectCount(buildQuery(criteria));
        return total == null ? 0L : total;
    }

    private LambdaQueryWrapper<ProductSpuPO> buildQuery(SpuQueryCriteria criteria) {
        var query = Wrappers.<ProductSpuPO>lambdaQuery()
                .eq(criteria.tenantId() != null, ProductSpuPO::getTenantId, criteria.tenantId())
                .eq(criteria.shopId() != null, ProductSpuPO::getShopId, criteria.shopId())
                .eq(criteria.status() != null, ProductSpuPO::getProductStatus, criteria.status())
                .eq(criteria.brandId() != null, ProductSpuPO::getBrandId, criteria.brandId())
                .in(criteria.spuIds() != null, ProductSpuPO::getId, criteria.spuIds())
                .ge(criteria.createdFrom() != null, ProductSpuPO::getCreatedAt, criteria.createdFrom())
                .le(criteria.createdTo() != null, ProductSpuPO::getCreatedAt, criteria.createdTo())
                .ge(criteria.updatedFrom() != null, ProductSpuPO::getUpdatedAt, criteria.updatedFrom())
                .le(criteria.updatedTo() != null, ProductSpuPO::getUpdatedAt, criteria.updatedTo());
        if (StringUtils.hasText(criteria.keyword())) {
            String trimmed = criteria.keyword().trim();
            query.and(wrapper -> wrapper.like(ProductSpuPO::getSpuName, trimmed)
                    .or()
                    .like(ProductSpuPO::getSpuCode, trimmed));
        }
        return query;
    }

    /** 排序字段已在应用层白名单校验，这里只按规范值映射固定列。 */
    private void applyOrder(LambdaQueryWrapper<ProductSpuPO> query, String sortBy, boolean ascending) {
        switch (sortBy == null ? "" : sortBy) {
            case "createdAt" -> {
                if (ascending) {
                    query.orderByAsc(ProductSpuPO::getCreatedAt);
                } else {
                    query.orderByDesc(ProductSpuPO::getCreatedAt);
                }
            }
            case "publishedAt" -> {
                if (ascending) {
                    query.orderByAsc(ProductSpuPO::getPublishedAt);
                } else {
                    query.orderByDesc(ProductSpuPO::getPublishedAt);
                }
            }
            default -> {
                if (ascending) {
                    query.orderByAsc(ProductSpuPO::getUpdatedAt);
                } else {
                    query.orderByDesc(ProductSpuPO::getUpdatedAt);
                }
            }
        }
        query.orderByDesc(ProductSpuPO::getId);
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
