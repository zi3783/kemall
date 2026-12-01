package com.kemall.product.brand.domain.repository;

import com.kemall.product.brand.domain.model.Brand;

import java.util.List;
import java.util.Optional;

/**
 * 品牌仓储端口。
 *
 * <p>所有查询带作用域（brandScope + tenantId），从存储层保证平台/租户隔离。</p>
 */
public interface BrandRepository {

    Optional<Brand> findByIdInScope(Long id, int brandScope, long tenantId);

    List<Brand> findPageInScope(int brandScope, long tenantId, Integer status, String keyword,
                                long offset, int size);

    long countInScope(int brandScope, long tenantId, Integer status, String keyword);

    boolean existsByCode(int brandScope, long tenantId, String brandCode, Long excludeId);

    boolean existsByName(int brandScope, long tenantId, String brandName, Long excludeId);

    void insert(Brand brand);

    void updateBasic(Long id, String brandName, String brandLogo, String brandDescription);

    void updateStatus(Long id, Integer status);

    void softDelete(Long id);

    long countSpuReferences(Long brandId);

    /**
     * 品牌使用范围校验：平台品牌全平台可用，租户品牌仅本租户可用。
     *
     * @param tenantId 使用方租户
     */
    Optional<Brand> findUsableBrand(Long brandId, long tenantId);
}
