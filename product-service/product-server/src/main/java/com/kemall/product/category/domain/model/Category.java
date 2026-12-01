package com.kemall.product.category.domain.model;

import com.kemall.product.api.enums.CategoryType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 分类聚合根（product_category）。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Category {

    private Long id;

    /** 1=平台，2=店铺 */
    private Integer categoryType;

    private Long tenantId;

    private Long shopId;

    /** 根分类为 0 */
    private Long parentId;

    private String categoryCode;

    private String categoryName;

    /** 层级，根分类为 1 */
    private Integer level;

    /** 祖先路径（含自身），形如 0/{id}/ */
    private String path;

    private String icon;

    private Integer sortNo;

    /** 0=禁用，1=启用 */
    private Integer status;

    private String description;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public boolean isPlatform() {
        return categoryType != null && categoryType == CategoryType.PLATFORM.getCode();
    }

    public boolean isRoot() {
        return parentId == null || parentId == 0L;
    }
}
