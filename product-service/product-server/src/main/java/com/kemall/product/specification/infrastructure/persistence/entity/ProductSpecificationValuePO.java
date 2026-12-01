package com.kemall.product.specification.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 规格值持久化对象（product_specification_value，仅 created_at）。
 */
@Data
@TableName("product_specification_value")
public class ProductSpecificationValuePO implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long spuId;

    private Long specificationId;

    private String valueCode;

    private String valueName;

    private Integer sortNo;

    private LocalDateTime createdAt;
}
