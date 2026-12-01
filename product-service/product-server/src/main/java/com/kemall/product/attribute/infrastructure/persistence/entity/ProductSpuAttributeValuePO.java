package com.kemall.product.attribute.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * SPU 属性值持久化对象（product_spu_attribute_value）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("product_spu_attribute_value")
public class ProductSpuAttributeValuePO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long spuId;

    private Long attributeId;

    /** JSON 原文 */
    private String valueJson;
}
