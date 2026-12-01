package com.kemall.product.category.domain.repository;

import com.kemall.product.category.domain.model.Category;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 分类仓储端口。
 *
 * <p>所有查询都带作用域（categoryType + tenantId + shopId），从存储层就保证平台/租户/店铺隔离。</p>
 */
public interface CategoryRepository {

    Optional<Category> findByIdInScope(Long id, int categoryType, long tenantId, long shopId);

    List<Category> findByIdsInScope(Collection<Long> ids, int categoryType, long tenantId, long shopId);

    List<Category> findPageInScope(int categoryType, long tenantId, long shopId,
                                   Long parentId, Integer status, String keyword,
                                   long offset, int size);

    long countInScope(int categoryType, long tenantId, long shopId,
                      Long parentId, Integer status, String keyword);

    List<Category> findAllInScope(int categoryType, long tenantId, long shopId, Integer status);

    boolean existsByCode(int categoryType, long tenantId, long shopId, String categoryCode, Long excludeId);

    boolean existsByName(int categoryType, long tenantId, long shopId,
                         Long parentId, String categoryName, Long excludeId);

    boolean existsChildren(int categoryType, long tenantId, long shopId, Long parentId);

    void insert(Category category);

    void updateBasic(Long id, String categoryName, String icon, Integer sortNo, String description);

    void updateStatus(Long id, Integer status);

    void updateSortNo(Long id, Integer sortNo);

    void updateParentId(Long id, Long parentId);

    /**
     * 批量重写子树路径与层级（包含自身）。
     *
     * @param oldPrefix 变更前的节点路径（含自身 id）
     * @param newPrefix 变更后的节点路径（含自身 id）
     * @param levelDelta 层级增量（新层级 - 旧层级）
     * @return 受影响行数
     */
    int moveSubtree(int categoryType, long tenantId, long shopId,
                    String oldPrefix, String newPrefix, int levelDelta);

    void softDelete(Long id);

    long countSpuReferences(Long categoryId);
}
