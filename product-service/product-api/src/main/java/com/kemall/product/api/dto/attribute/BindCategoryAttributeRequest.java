package com.kemall.product.api.dto.attribute;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 店铺分类绑定属性请求。
 */
@Data
public class BindCategoryAttributeRequest implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @NotNull(message = "属性 ID 不能为空")
    private Long attributeId;

    /** 排序值，为空时追加到末尾 */
    @Min(value = 0, message = "排序值不能为负数")
    private Integer sortNo;
}
