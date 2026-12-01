package com.kemall.product.brand.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kemall.product.api.enums.BrandScope;
import com.kemall.product.brand.domain.model.Brand;
import com.kemall.product.brand.domain.repository.BrandRepository;
import com.kemall.product.brand.infrastructure.persistence.entity.ProductBrandPO;
import com.kemall.product.brand.infrastructure.persistence.mapper.BrandSpuReferenceMapper;
import com.kemall.product.brand.infrastructure.persistence.mapper.ProductBrandMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 品牌仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class BrandRepositoryImpl implements BrandRepository {

    /** 租户品牌当前固定 shop_id=0 */
    private static final long FIXED_SHOP_ID = 0L;

    private final ProductBrandMapper brandMapper;

    private final BrandSpuReferenceMapper spuReferenceMapper;

    @Override
    public Optional<Brand> findByIdInScope(Long id, int brandScope, long tenantId) {
        return Optional.ofNullable(brandMapper.selectOne(scopeQuery(brandScope, tenantId)
                        .eq(ProductBrandPO::getId, id)))
                .map(this::toDomain);
    }

    @Override
    public List<Brand> findPageInScope(int brandScope, long tenantId, Integer status, String keyword,
                                       long offset, int size) {
        Page<ProductBrandPO> page = Page.of(offset / size + 1, size);
        return brandMapper.selectPage(page, listQuery(brandScope, tenantId, status, keyword))
                .getRecords()
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long countInScope(int brandScope, long tenantId, Integer status, String keyword) {
        Long total = brandMapper.selectCount(listQuery(brandScope, tenantId, status, keyword));
        return total == null ? 0L : total;
    }

    @Override
    public boolean existsByCode(int brandScope, long tenantId, String brandCode, Long excludeId) {
        Long total = brandMapper.selectCount(scopeQuery(brandScope, tenantId)
                .eq(ProductBrandPO::getBrandCode, brandCode)
                .ne(excludeId != null, ProductBrandPO::getId, excludeId));
        return total != null && total > 0;
    }

    @Override
    public boolean existsByName(int brandScope, long tenantId, String brandName, Long excludeId) {
        Long total = brandMapper.selectCount(scopeQuery(brandScope, tenantId)
                .eq(ProductBrandPO::getBrandName, brandName)
                .ne(excludeId != null, ProductBrandPO::getId, excludeId));
        return total != null && total > 0;
    }

    @Override
    public void insert(Brand brand) {
        ProductBrandPO po = new ProductBrandPO();
        po.setId(brand.getId());
        po.setBrandScope(brand.getBrandScope());
        po.setTenantId(brand.getTenantId());
        po.setShopId(brand.getShopId());
        po.setBrandCode(brand.getBrandCode());
        po.setBrandName(brand.getBrandName());
        po.setBrandLogo(brand.getBrandLogo());
        po.setBrandDescription(brand.getBrandDescription());
        po.setStatus(brand.getStatus());
        po.setDeleted(0);
        brandMapper.insert(po);
        brand.setCreatedAt(po.getCreatedAt());
        brand.setUpdatedAt(po.getUpdatedAt());
    }

    @Override
    public void updateBasic(Long id, String brandName, String brandLogo, String brandDescription) {
        brandMapper.update(null, Wrappers.<ProductBrandPO>lambdaUpdate()
                .eq(ProductBrandPO::getId, id)
                .set(ProductBrandPO::getBrandName, brandName)
                .set(ProductBrandPO::getBrandLogo, brandLogo)
                .set(ProductBrandPO::getBrandDescription, brandDescription));
    }

    @Override
    public void updateStatus(Long id, Integer status) {
        brandMapper.update(null, Wrappers.<ProductBrandPO>lambdaUpdate()
                .eq(ProductBrandPO::getId, id)
                .set(ProductBrandPO::getStatus, status));
    }

    @Override
    public void softDelete(Long id) {
        brandMapper.deleteById(id);
    }

    @Override
    public long countSpuReferences(Long brandId) {
        return spuReferenceMapper.countByBrandId(brandId);
    }

    @Override
    public Optional<Brand> findUsableBrand(Long brandId, long tenantId) {
        return Optional.ofNullable(brandMapper.selectOne(Wrappers.<ProductBrandPO>lambdaQuery()
                        .eq(ProductBrandPO::getId, brandId)
                        .and(w -> w.eq(ProductBrandPO::getBrandScope, BrandScope.PLATFORM.getCode())
                                .or(t -> t.eq(ProductBrandPO::getBrandScope, BrandScope.TENANT.getCode())
                                        .eq(ProductBrandPO::getTenantId, tenantId)))))
                .map(this::toDomain);
    }

    private LambdaQueryWrapper<ProductBrandPO> scopeQuery(int brandScope, long tenantId) {
        return Wrappers.<ProductBrandPO>lambdaQuery()
                .eq(ProductBrandPO::getBrandScope, brandScope)
                .eq(ProductBrandPO::getTenantId, tenantId)
                .eq(ProductBrandPO::getShopId, FIXED_SHOP_ID);
    }

    private LambdaQueryWrapper<ProductBrandPO> listQuery(int brandScope, long tenantId,
                                                         Integer status, String keyword) {
        LambdaQueryWrapper<ProductBrandPO> query = scopeQuery(brandScope, tenantId);
        if (status != null) {
            query.eq(ProductBrandPO::getStatus, status);
        }
        if (keyword != null && !keyword.isBlank()) {
            String trimmed = keyword.trim();
            query.and(w -> w.like(ProductBrandPO::getBrandName, trimmed)
                    .or()
                    .like(ProductBrandPO::getBrandCode, trimmed));
        }
        return query.orderByDesc(ProductBrandPO::getId);
    }

    private Brand toDomain(ProductBrandPO po) {
        if (po == null) {
            return null;
        }
        return Brand.builder()
                .id(po.getId())
                .brandScope(po.getBrandScope())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .brandCode(po.getBrandCode())
                .brandName(po.getBrandName())
                .brandLogo(po.getBrandLogo())
                .brandDescription(po.getBrandDescription())
                .status(po.getStatus())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
