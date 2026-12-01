package com.kemall.product.category.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 分类持久化对象（product_category）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("product_category")
public class ProductCategoryPO extends BasePO {

    private static final long serialVersionUID = 1L;

    /** 1=平台，2=店铺 */
    private Integer categoryType;

    private Long tenantId;

    private Long shopId;

    private Long parentId;

    private String categoryCode;

    private String categoryName;

    private Integer level;

    private String path;

    private String icon;

    private Integer sortNo;

    private Integer status;

    private String description;

    @TableLogic
    private Integer deleted;
}
