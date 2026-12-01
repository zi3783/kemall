package com.kemall.product.category.domain.exception;

import java.util.Map;

/**
 * 分类不存在。
 */
public class CategoryNotFoundException extends CategoryDomainException {

    private static final long serialVersionUID = 1L;

    public CategoryNotFoundException(Long categoryId) {
        super(CategoryErrorCode.CATEGORY_NOT_FOUND, Map.of("categoryId", categoryId));
    }
}
