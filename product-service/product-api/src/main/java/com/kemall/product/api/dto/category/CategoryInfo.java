package com.kemall.product.api.dto.category;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 分类信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CategoryInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** 1=平台，2=店铺 */
    private Integer categoryType;

    private Long tenantId;

    private Long shopId;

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
}
