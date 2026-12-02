package com.kemall.product.api.dto.spu;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * SPU 分类关联排序项。
 */
@Data
public class SortSpuCategoryItem implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "分类 ID 不能为空")
    private Long categoryId;

    @NotNull(message = "排序值不能为空")
    @Min(value = 0, message = "排序值不能为负数")
    private Integer sortNo;
}
