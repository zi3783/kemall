package com.kemall.product.api.dto.spu;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * SPU 分类关联信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SpuCategoryInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long categoryId;

    /** 1=平台分类，2=商家分类 */
    private Integer categoryType;

    private String categoryCode;

    private String categoryName;

    /** 分类自身状态：0=禁用，1=启用 */
    private Integer categoryStatus;

    private Integer sortNo;
}
