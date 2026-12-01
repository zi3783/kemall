package com.kemall.product.brand.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 品牌聚合根（product_brand）。
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Brand {

    private Long id;

    /** 1=平台，2=租户 */
    private Integer brandScope;

    /** 平台品牌为 0，租户品牌为所属租户 */
    private Long tenantId;

    /** 租户品牌当前固定为 0 */
    private Long shopId;

    private String brandCode;

    private String brandName;

    private String brandLogo;

    private String brandDescription;

    /** 0=禁用，1=启用 */
    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
