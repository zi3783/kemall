package com.kemall.product.specification.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 规格维度（product_specification，SPU 级销售规格轴）。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Specification {

    private Long id;

    private Long tenantId;

    private Long shopId;

    private Long spuId;

    private String specCode;

    private String specName;

    private Integer sortNo;

    private LocalDateTime createdAt;
}
