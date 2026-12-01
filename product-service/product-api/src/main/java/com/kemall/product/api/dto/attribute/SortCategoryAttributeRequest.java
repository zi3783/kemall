package com.kemall.product.api.dto.attribute;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 分类属性批量排序请求。
 */
@Data
public class SortCategoryAttributeRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @Valid
    @NotEmpty(message = "排序项不能为空")
    @Size(max = 200, message = "单次最多调整 200 个属性")
    private List<CategoryAttributeSortItem> items;
}
