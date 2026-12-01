package com.kemall.product.attribute.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 分类-属性关联（product_category_attribute）。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CategoryAttribute {

    private Long id;

    private Long categoryId;

    private Long attributeId;

    private Integer sortNo;

    private LocalDateTime createdAt;
}
