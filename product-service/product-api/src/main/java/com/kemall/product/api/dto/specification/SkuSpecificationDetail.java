package com.kemall.product.api.dto.specification;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * SKU 规格绑定明细（含规格与规格值名称）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SkuSpecificationDetail implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long specificationId;

    private String specCode;

    private String specName;

    private Long specificationValueId;

    private String valueCode;

    private String valueName;
}
