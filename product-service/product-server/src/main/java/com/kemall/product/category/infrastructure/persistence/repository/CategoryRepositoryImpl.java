package com.kemall.product.category.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.kemall.product.category.domain.model.Category;
import com.kemall.product.category.domain.repository.CategoryRepository;
import com.kemall.product.category.infrastructure.persistence.entity.ProductCategoryPO;
import com.kemall.product.category.infrastructure.persistence.mapper.CategorySpuReferenceMapper;
import com.kemall.product.category.infrastructure.persistence.mapper.ProductCategoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 分类仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class CategoryRepositoryImpl implements CategoryRepository {

    private final ProductCategoryMapper categoryMapper;

    private final CategorySpuReferenceMapper spuReferenceMapper;

    @Override
    public Optional<Category> findByIdInScope(Long id, int categoryType, long tenantId, long shopId) {
        return Optional.ofNullable(categoryMapper.selectOne(scopeQuery(categoryType, tenantId, shopId)
                        .eq(ProductCategoryPO::getId, id)))
                .map(this::toDomain);
    }

    @Override
    public List<Category> findByIdsInScope(Collection<Long> ids, int categoryType, long tenantId, long shopId) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return categoryMapper.selectList(scopeQuery(categoryType, tenantId, shopId)
                        .in(ProductCategoryPO::getId, ids))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<Category> findPageInScope(int categoryType, long tenantId, long shopId,
                                          Long parentId, Integer status, String keyword,
                                          long offset, int size) {
        Page<ProductCategoryPO> page = Page.of(offset / size + 1, size);
        return categoryMapper.selectPage(page,
                        listQuery(categoryType, tenantId, shopId, parentId, status, keyword))
                .getRecords()
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long countInScope(int categoryType, long tenantId, long shopId,
                             Long parentId, Integer status, String keyword) {
        Long total = categoryMapper.selectCount(
                listQuery(categoryType, tenantId, shopId, parentId, status, keyword));
        return total == null ? 0L : total;
    }

    @Override
    public List<Category> findAllInScope(int categoryType, long tenantId, long shopId, Integer status) {
        LambdaQueryWrapper<ProductCategoryPO> query = scopeQuery(categoryType, tenantId, shopId);
        if (status != null) {
            query.eq(ProductCategoryPO::getStatus, status);
        }
        return categoryMapper.selectList(query
                        .orderByAsc(ProductCategoryPO::getSortNo)
                        .orderByAsc(ProductCategoryPO::getId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public boolean existsByCode(int categoryType, long tenantId, long shopId,
                                String categoryCode, Long excludeId) {
        LambdaQueryWrapper<ProductCategoryPO> query = scopeQuery(categoryType, tenantId, shopId)
                .eq(ProductCategoryPO::getCategoryCode, categoryCode)
                .ne(excludeId != null, ProductCategoryPO::getId, excludeId);
        Long total = categoryMapper.selectCount(query);
        return total != null && total > 0;
    }

    @Override
    public boolean existsByName(int categoryType, long tenantId, long shopId,
                                Long parentId, String categoryName, Long excludeId) {
        LambdaQueryWrapper<ProductCategoryPO> query = scopeQuery(categoryType, tenantId, shopId)
                .eq(ProductCategoryPO::getParentId, parentId)
                .eq(ProductCategoryPO::getCategoryName, categoryName)
                .ne(excludeId != null, ProductCategoryPO::getId, excludeId);
        Long total = categoryMapper.selectCount(query);
        return total != null && total > 0;
    }

    @Override
    public boolean existsChildren(int categoryType, long tenantId, long shopId, Long parentId) {
        Long total = categoryMapper.selectCount(scopeQuery(categoryType, tenantId, shopId)
                .eq(ProductCategoryPO::getParentId, parentId));
        return total != null && total > 0;
    }

    @Override
    public void insert(Category category) {
        ProductCategoryPO po = new ProductCategoryPO();
        po.setId(category.getId());
        po.setCategoryType(category.getCategoryType());
        po.setTenantId(category.getTenantId());
        po.setShopId(category.getShopId());
        po.setParentId(category.getParentId());
        po.setCategoryCode(category.getCategoryCode());
        po.setCategoryName(category.getCategoryName());
        po.setLevel(category.getLevel());
        po.setPath(category.getPath());
        po.setIcon(category.getIcon());
        po.setSortNo(category.getSortNo());
        po.setStatus(category.getStatus());
        po.setDescription(category.getDescription());
        po.setDeleted(0);
        categoryMapper.insert(po);
        category.setCreatedAt(po.getCreatedAt());
        category.setUpdatedAt(po.getUpdatedAt());
    }

    @Override
    public void updateBasic(Long id, String categoryName, String icon, Integer sortNo, String description) {
        categoryMapper.update(null, Wrappers.<ProductCategoryPO>lambdaUpdate()
                .eq(ProductCategoryPO::getId, id)
                .set(ProductCategoryPO::getCategoryName, categoryName)
                .set(ProductCategoryPO::getIcon, icon)
                .set(ProductCategoryPO::getSortNo, sortNo)
                .set(ProductCategoryPO::getDescription, description)
                .set(ProductCategoryPO::getUpdatedAt, LocalDateTime.now()));
    }

    @Override
    public void updateStatus(Long id, Integer status) {
        categoryMapper.update(null, Wrappers.<ProductCategoryPO>lambdaUpdate()
                .eq(ProductCategoryPO::getId, id)
                .set(ProductCategoryPO::getStatus, status)
                .set(ProductCategoryPO::getUpdatedAt, LocalDateTime.now()));
    }

    @Override
    public void updateSortNo(Long id, Integer sortNo) {
        categoryMapper.update(null, Wrappers.<ProductCategoryPO>lambdaUpdate()
                .eq(ProductCategoryPO::getId, id)
                .set(ProductCategoryPO::getSortNo, sortNo)
                .set(ProductCategoryPO::getUpdatedAt, LocalDateTime.now()));
    }

    @Override
    public void updateParentId(Long id, Long parentId) {
        categoryMapper.update(null, Wrappers.<ProductCategoryPO>lambdaUpdate()
                .eq(ProductCategoryPO::getId, id)
                .set(ProductCategoryPO::getParentId, parentId)
                .set(ProductCategoryPO::getUpdatedAt, LocalDateTime.now()));
    }

    @Override
    public int moveSubtree(int categoryType, long tenantId, long shopId,
                           String oldPrefix, String newPrefix, int levelDelta) {
        return categoryMapper.updateSubtreePath(categoryType, tenantId, shopId,
                oldPrefix, newPrefix, levelDelta);
    }

    @Override
    public void softDelete(Long id) {
        categoryMapper.deleteById(id);
    }

    @Override
    public long countSpuReferences(Long categoryId) {
        return spuReferenceMapper.countByCategoryId(categoryId);
    }

    private LambdaQueryWrapper<ProductCategoryPO> scopeQuery(int categoryType, long tenantId, long shopId) {
        return Wrappers.<ProductCategoryPO>lambdaQuery()
                .eq(ProductCategoryPO::getCategoryType, categoryType)
                .eq(ProductCategoryPO::getTenantId, tenantId)
                .eq(ProductCategoryPO::getShopId, shopId);
    }

    private LambdaQueryWrapper<ProductCategoryPO> listQuery(int categoryType, long tenantId, long shopId,
                                                            Long parentId, Integer status, String keyword) {
        LambdaQueryWrapper<ProductCategoryPO> query = scopeQuery(categoryType, tenantId, shopId);
        if (parentId != null) {
            query.eq(ProductCategoryPO::getParentId, parentId);
        }
        if (status != null) {
            query.eq(ProductCategoryPO::getStatus, status);
        }
        if (keyword != null && !keyword.isBlank()) {
            String trimmed = keyword.trim();
            query.and(w -> w.like(ProductCategoryPO::getCategoryName, trimmed)
                    .or()
                    .like(ProductCategoryPO::getCategoryCode, trimmed));
        }
        return query.orderByAsc(ProductCategoryPO::getSortNo)
                .orderByAsc(ProductCategoryPO::getId);
    }

    private Category toDomain(ProductCategoryPO po) {
        if (po == null) {
            return null;
        }
        return Category.builder()
                .id(po.getId())
                .categoryType(po.getCategoryType())
                .tenantId(po.getTenantId())
                .shopId(po.getShopId())
                .parentId(po.getParentId())
                .categoryCode(po.getCategoryCode())
                .categoryName(po.getCategoryName())
                .level(po.getLevel())
                .path(po.getPath())
                .icon(po.getIcon())
                .sortNo(po.getSortNo())
                .status(po.getStatus())
                .description(po.getDescription())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .build();
    }
}
