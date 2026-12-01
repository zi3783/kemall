package com.kemall.product.attribute.domain.model;

import com.kemall.product.api.dto.attribute.AttributeOption;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 属性定义聚合根（product_attribute）。
 *
 * <p>平台属性：attributeScope=1，tenantId=0，shopId=0；
 * 店铺属性：attributeScope=2，tenantId&gt;0，shopId&gt;0。</p>
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Attribute {

    private Long id;

    /** 1=平台，2=店铺 */
    private Integer attributeScope;

    private Long tenantId;

    private Long shopId;

    private String attributeCode;

    private String attributeName;

    /** 1=文本，2=数值，3=单选，4=多选，5=布尔 */
    private Integer inputType;

    /** 仅单选/多选有值 */
    private List<AttributeOption> options;

    /** 0=否，1=是 */
    private Integer required;

    private Integer searchable;

    private Integer filterable;

    /** 0=禁用，1=启用 */
    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public boolean isPlatform() {
        return attributeScope != null && attributeScope == 1;
    }
}
