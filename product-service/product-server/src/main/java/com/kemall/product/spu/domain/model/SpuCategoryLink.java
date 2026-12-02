package com.kemall.product.spu.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * SPU 分类关联（product_spu_category）。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SpuCategoryLink {

    private Long id;

    private Long spuId;

    private Long categoryId;

    /** 1=平台分类，2=商家分类 */
    private Integer categoryType;

    private Long tenantId;

    private Long shopId;

    private Integer sortNo;

    private LocalDateTime createdAt;
}
