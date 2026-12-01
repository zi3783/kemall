package com.kemall.product.api.dto.attribute;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 店铺分类属性配置信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CategoryAttributeInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long attributeId;

    /** 1=平台，2=店铺 */
    private Integer attributeScope;

    private String attributeCode;

    private String attributeName;

    /** 1=文本，2=数值，3=单选，4=多选，5=布尔 */
    private Integer inputType;

    private List<AttributeOption> options;

    private Integer required;

    private Integer searchable;

    private Integer filterable;

    /** 0=禁用，1=启用 */
    private Integer status;

    /** 分类下的排序值 */
    private Integer sortNo;
}
