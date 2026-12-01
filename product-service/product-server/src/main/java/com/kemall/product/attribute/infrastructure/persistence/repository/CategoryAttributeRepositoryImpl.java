package com.kemall.product.attribute.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.kemall.product.attribute.domain.model.CategoryAttribute;
import com.kemall.product.attribute.domain.repository.CategoryAttributeRepository;
import com.kemall.product.attribute.infrastructure.persistence.entity.ProductCategoryAttributePO;
import com.kemall.product.attribute.infrastructure.persistence.mapper.ProductCategoryAttributeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 分类-属性关联仓储实现。
 */
@Repository
@RequiredArgsConstructor
public class CategoryAttributeRepositoryImpl implements CategoryAttributeRepository {

    private final ProductCategoryAttributeMapper categoryAttributeMapper;

    @Override
    public List<CategoryAttribute> findByCategoryId(Long categoryId) {
        return categoryAttributeMapper.selectList(Wrappers.<ProductCategoryAttributePO>lambdaQuery()
                        .eq(ProductCategoryAttributePO::getCategoryId, categoryId)
                        .orderByAsc(ProductCategoryAttributePO::getSortNo)
                        .orderByAsc(ProductCategoryAttributePO::getId))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<CategoryAttribute> findByCategoryIds(Collection<Long> categoryIds) {
        if (categoryIds == null || categoryIds.isEmpty()) {
            return List.of();
        }
        return categoryAttributeMapper.selectList(Wrappers.<ProductCategoryAttributePO>lambdaQuery()
                        .in(ProductCategoryAttributePO::getCategoryId, categoryIds))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<CategoryAttribute> findByCategoryIdAndAttributeId(Long categoryId, Long attributeId) {
        return Optional.ofNullable(categoryAttributeMapper.selectOne(
                        Wrappers.<ProductCategoryAttributePO>lambdaQuery()
                                .eq(ProductCategoryAttributePO::getCategoryId, categoryId)
                                .eq(ProductCategoryAttributePO::getAttributeId, attributeId)))
                .map(this::toDomain);
    }

    @Override
    public long countByCategoryId(Long categoryId) {
        Long total = categoryAttributeMapper.selectCount(
                Wrappers.<ProductCategoryAttributePO>lambdaQuery()
                        .eq(ProductCategoryAttributePO::getCategoryId, categoryId));
        return total == null ? 0L : total;
    }

    @Override
    public long countByAttributeId(Long attributeId) {
        Long total = categoryAttributeMapper.selectCount(
                Wrappers.<ProductCategoryAttributePO>lambdaQuery()
                        .eq(ProductCategoryAttributePO::getAttributeId, attributeId));
        return total == null ? 0L : total;
    }

    @Override
    public void insert(CategoryAttribute categoryAttribute) {
        ProductCategoryAttributePO po = new ProductCategoryAttributePO();
        po.setId(categoryAttribute.getId() == null ? IdWorker.getId() : categoryAttribute.getId());
        po.setCategoryId(categoryAttribute.getCategoryId());
        po.setAttributeId(categoryAttribute.getAttributeId());
        po.setSortNo(categoryAttribute.getSortNo());
        po.setCreatedAt(LocalDateTime.now());
        categoryAttributeMapper.insert(po);
        categoryAttribute.setId(po.getId());
        categoryAttribute.setCreatedAt(po.getCreatedAt());
    }

    @Override
    public void deleteById(Long id) {
        categoryAttributeMapper.deleteById(id);
    }

    @Override
    public void updateSortNo(Long categoryId, Long attributeId, Integer sortNo) {
        categoryAttributeMapper.update(null, Wrappers.<ProductCategoryAttributePO>lambdaUpdate()
                .eq(ProductCategoryAttributePO::getCategoryId, categoryId)
                .eq(ProductCategoryAttributePO::getAttributeId, attributeId)
                .set(ProductCategoryAttributePO::getSortNo, sortNo));
    }

    private CategoryAttribute toDomain(ProductCategoryAttributePO po) {
        if (po == null) {
            return null;
        }
        return CategoryAttribute.builder()
                .id(po.getId())
                .categoryId(po.getCategoryId())
                .attributeId(po.getAttributeId())
                .sortNo(po.getSortNo())
                .createdAt(po.getCreatedAt())
                .build();
    }
}
