package com.kemall.product.spu.domain.repository;

import com.kemall.product.spu.domain.model.SpuCategoryLink;

import java.util.Collection;
import java.util.List;

/**
 * SPU 分类关联仓储端口。
 */
public interface SpuCategoryRepository {

    List<SpuCategoryLink> findBySpuId(long tenantId, long shopId, Long spuId);

    /**
     * 平台视角按 SPU 批量查询分类关联（不限租户/店铺，供 SKU 快照批量回填类目）。
     *
     * <p>排序：category_type 升序（平台类目 1 优先）→ sort_no 升序 → id 升序，
     * 调用方取每 SPU 的首条作为主类目。</p>
     */
    List<SpuCategoryLink> findBySpuIdsGlobal(Collection<Long> spuIds);

    /** 按分类反查 SPU（用于列表按分类过滤）。 */
    List<Long> findSpuIdsByCategory(long tenantId, long shopId, Long categoryId);

    /** 按分类反查 SPU（平台视角，不限租户/店铺）。 */
    List<Long> findSpuIdsByCategoryGlobal(Long categoryId);

    void deleteBySpuId(long tenantId, long shopId, Long spuId);

    void deleteBySpuIdAndCategoryId(Long spuId, Long categoryId);

    void insert(SpuCategoryLink link);

    void updateSortNo(Long spuId, Long categoryId, Integer sortNo);
}
