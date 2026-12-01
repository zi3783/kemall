package com.kemall.product.api.dto.specification;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 规格批量排序请求（规格维度与规格值共用）。
 */
@Data
public class SortSpecificationsRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @Valid
    @NotEmpty(message = "排序项不能为空")
    @Size(max = 200, message = "单次最多调整 200 项")
    private List<SortSpecificationItem> items;
}
