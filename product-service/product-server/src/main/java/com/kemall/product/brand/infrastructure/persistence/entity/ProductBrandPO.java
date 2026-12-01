package com.kemall.product.brand.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 品牌持久化对象（product_brand）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("product_brand")
public class ProductBrandPO extends BasePO {

    private static final long serialVersionUID = 1L;

    /** 1=平台，2=租户 */
    private Integer brandScope;

    private Long tenantId;

    /** 租户品牌当前固定为 0 */
    private Long shopId;

    private String brandCode;

    private String brandName;

    private String brandLogo;

    private String brandDescription;

    private Integer status;

    @TableLogic
    private Integer deleted;
}
