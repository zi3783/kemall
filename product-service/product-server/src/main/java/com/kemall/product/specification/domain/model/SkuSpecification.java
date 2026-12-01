package com.kemall.product.specification.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * SKU 规格值绑定（product_sku_specification）。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SkuSpecification {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long spuId;

    private Long skuId;

    private Long specificationId;

    private Long specificationValueId;

    private LocalDateTime createdAt;
}
