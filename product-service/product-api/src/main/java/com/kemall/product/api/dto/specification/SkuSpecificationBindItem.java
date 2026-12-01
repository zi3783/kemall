package com.kemall.product.api.dto.specification;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * SKU 规格绑定项。
 */
@Data
public class SkuSpecificationBindItem implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "规格 ID 不能为空")
    private Long specificationId;

    @NotNull(message = "规格值 ID 不能为空")
    private Long specificationValueId;
}
