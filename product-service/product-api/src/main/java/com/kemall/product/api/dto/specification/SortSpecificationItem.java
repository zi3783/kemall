package com.kemall.product.api.dto.specification;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 规格排序项（规格维度与规格值共用）。
 */
@Data
public class SortSpecificationItem implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "ID 不能为空")
    private Long id;

    @NotNull(message = "排序值不能为空")
    @Min(value = 0, message = "排序值不能为负数")
    private Integer sortNo;
}
