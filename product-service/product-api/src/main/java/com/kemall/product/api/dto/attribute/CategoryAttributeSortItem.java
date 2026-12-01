package com.kemall.product.api.dto.attribute;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 分类属性排序项。
 */
@Data
public class CategoryAttributeSortItem implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "属性 ID 不能为空")
    private Long attributeId;

    @NotNull(message = "排序值不能为空")
    @Min(value = 0, message = "排序值不能为负数")
    private Integer sortNo;
}
