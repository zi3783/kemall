package com.kemall.product.specification.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * SKU 规格值绑定持久化对象（product_sku_specification，仅 created_at）。
 */
@Data
@TableName("product_sku_specification")
public class ProductSkuSpecificationPO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long spuId;

    private Long skuId;

    private Long specificationId;

    private Long specificationValueId;

    private LocalDateTime createdAt;
}
