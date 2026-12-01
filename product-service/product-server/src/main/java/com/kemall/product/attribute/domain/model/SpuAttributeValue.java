package com.kemall.product.attribute.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * SPU 属性值（product_spu_attribute_value）。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SpuAttributeValue {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long spuId;

    private Long attributeId;

    /** JSON 原文，形如 "黑色" / 12.5 / true / ["A","B"] */
    private String valueJson;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
