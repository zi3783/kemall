package com.kemall.product.spu.domain.repository;

import com.kemall.product.spu.domain.model.SpuCategoryLink;

import java.util.List;

/**
 * SPU 分类关联仓储端口。
 */
public interface SpuCategoryRepository {

    List<SpuCategoryLink> findBySpuId(long tenantId, long shopId, Long spuId);

    /** 按分类反查 SPU（用于列表按分类过滤）。 */
    List<Long> findSpuIdsByCategory(long tenantId, long shopId, Long categoryId);

    /** 按分类反查 SPU（平台视角，不限租户/店铺）。 */
    List<Long> findSpuIdsByCategoryGlobal(Long categoryId);

    void deleteBySpuId(long tenantId, long shopId, Long spuId);

    void deleteBySpuIdAndCategoryId(Long spuId, Long categoryId);

    void insert(SpuCategoryLink link);

    void updateSortNo(Long spuId, Long categoryId, Integer sortNo);
}
