package com.kemall.product.api.dto.specification;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 规格组合中的单个取值。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SpecCombinationValue implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long specificationId;

    private String specCode;

    private Long specificationValueId;

    private String valueCode;
}
