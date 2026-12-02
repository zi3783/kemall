package com.kemall.product.api.dto.spu;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * SPU 分类关联排序请求。
 */
@Data
public class SortSpuCategoryRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @Valid
    @NotEmpty(message = "排序项不能为空")
    @Size(max = 25, message = "单次最多调整 25 条分类关联")
    private List<SortSpuCategoryItem> items;
}
