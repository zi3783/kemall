package com.kemall.product.api.dto.attribute;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 属性信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AttributeInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** 作用域：1=平台，2=店铺 */
    private Integer attributeScope;

    /** 平台属性恒为 0 */
    private Long tenantId;

    /** 平台属性恒为 0 */
    private Long shopId;

    private String attributeCode;

    private String attributeName;

    /** 1=文本，2=数值，3=单选，4=多选，5=布尔 */
    private Integer inputType;

    private List<AttributeOption> options;

    /** 0=否，1=是 */
    private Integer required;

    private Integer searchable;

    private Integer filterable;

    /** 0=禁用，1=启用 */
    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
