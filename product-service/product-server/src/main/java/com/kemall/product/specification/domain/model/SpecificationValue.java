package com.kemall.product.specification.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 规格值（product_specification_value）。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SpecificationValue {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long spuId;

    private Long specificationId;

    private String valueCode;

    private String valueName;

    private Integer sortNo;

    private LocalDateTime createdAt;
}
