package com.kemall.product.attribute.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 属性定义持久化对象（product_attribute）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("product_attribute")
public class ProductAttributePO extends BasePO {

    private static final long serialVersionUID = 1L;

    /** 1=平台，2=店铺 */
    private Integer attributeScope;

    private Long tenantId;

    private Long shopId;

    private String attributeCode;

    private String attributeName;

    /** 1=text，2=number，3=select，4=multi-select，5=boolean */
    private Integer inputType;

    /** 选项 JSON 原文，仅单选/多选有值 */
    private String optionsJson;

    private Integer required;

    private Integer searchable;

    private Integer filterable;

    private Integer status;

    @TableLogic
    private Integer deleted;
}
