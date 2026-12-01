package com.kemall.product.attribute.domain.repository;

import com.kemall.product.attribute.domain.model.CategoryAttribute;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 分类-属性关联仓储端口。
 */
public interface CategoryAttributeRepository {

    List<CategoryAttribute> findByCategoryId(Long categoryId);

    List<CategoryAttribute> findByCategoryIds(Collection<Long> categoryIds);

    Optional<CategoryAttribute> findByCategoryIdAndAttributeId(Long categoryId, Long attributeId);

    long countByCategoryId(Long categoryId);

    long countByAttributeId(Long attributeId);

    void insert(CategoryAttribute categoryAttribute);

    void deleteById(Long id);

    void updateSortNo(Long categoryId, Long attributeId, Integer sortNo);
}
