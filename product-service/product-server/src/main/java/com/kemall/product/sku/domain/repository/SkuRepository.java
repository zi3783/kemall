package com.kemall.product.sku.domain.repository;

import com.kemall.product.sku.domain.model.Sku;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * SKU 仓储端口。
 */
public interface SkuRepository {

    List<Sku> findBySpuId(long tenantId, long shopId, Long spuId, Integer status, String keyword);

    Optional<Sku> findByIdInScope(long tenantId, long shopId, Long spuId, Long id);

    /** 按 SKU 编码反查所属 SPU（商家作用域，用于列表过滤）。 */
    List<Long> findSpuIdsBySkuCode(long tenantId, long shopId, String skuCode);

    /** 按 SKU 编码反查所属 SPU（平台视角，不限租户/店铺）。 */
    List<Long> findSpuIdsBySkuCodeGlobal(String skuCode);

    boolean existsByCode(long tenantId, long shopId, String skuCode, Long excludeId);

    long countByBarcode(long tenantId, long shopId, String barcode, Long excludeId);

    /** 平台视角按 ID 批量查询（不限租户/店铺，已删除的自动排除）。 */
    List<Sku> findByIdsGlobal(Collection<Long> ids);

    void insert(Sku sku);

    void updateBasic(Sku sku);

    void updateSpec(Long id, String specJson, String specHash);

    void updateStatus(Long id, Integer status);

    void softDelete(Long id);
}
