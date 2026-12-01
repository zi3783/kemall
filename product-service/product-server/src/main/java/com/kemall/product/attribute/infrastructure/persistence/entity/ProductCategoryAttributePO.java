package com.kemall.product.attribute.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 分类-属性关联持久化对象（product_category_attribute，仅 created_at，无 updated_at）。
 */
@Data
@TableName("product_category_attribute")
public class ProductCategoryAttributePO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long categoryId;

    private Long attributeId;

    private Integer sortNo;

    private LocalDateTime createdAt;
}
