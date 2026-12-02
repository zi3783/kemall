package com.kemall.product.spu.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * SPU 分类关联持久化对象（product_spu_category，仅 created_at）。
 */
@Data
@TableName("product_spu_category")
public class ProductSpuCategoryPO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long spuId;

    private Long categoryId;

    /** 1=平台分类，2=商家分类 */
    private Integer categoryType;

    private Long tenantId;

    private Long shopId;

    private Integer sortNo;

    private LocalDateTime createdAt;
}
