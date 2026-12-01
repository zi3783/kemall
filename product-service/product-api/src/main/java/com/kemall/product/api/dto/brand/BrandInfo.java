package com.kemall.product.api.dto.brand;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 品牌信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BrandInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    /** 1=平台，2=租户 */
    private Integer brandScope;

    /** 平台品牌为 0，租户品牌为所属租户 */
    private Long tenantId;

    private String brandCode;

    private String brandName;

    private String brandLogo;

    private String brandDescription;

    /** 0=禁用，1=启用 */
    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
