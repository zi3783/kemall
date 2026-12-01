package com.kemall.product.api.dto.category;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 分类树节点。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CategoryTreeInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long parentId;

    private String categoryCode;

    private String categoryName;

    private Integer level;

    private String icon;

    private Integer sortNo;

    /** 0=禁用，1=启用 */
    private Integer status;

    private List<CategoryTreeInfo> children;
}
