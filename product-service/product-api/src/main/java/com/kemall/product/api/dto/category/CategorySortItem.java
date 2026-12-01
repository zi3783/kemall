package com.kemall.product.api.dto.category;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 分类排序项。
 */
@Data
public class CategorySortItem implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "分类 ID 不能为空")
    private Long id;

    @NotNull(message = "排序值不能为空")
    @Min(value = 0, message = "排序值不能为负数")
    private Integer sortNo;
}
