package com.kemall.product.sku.infrastructure.persistence.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.kemall.common.data.entity.BasePO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * SKU 持久化对象（product_sku）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("product_sku")
public class ProductSkuPO extends BasePO {

    private static final long serialVersionUID = 1L;

    private Long tenantId;

    private Long shopId;

    private Long spuId;

    private String skuCode;

    private String skuName;

    private String barcode;

    /** JSON 列，按字符串读写 */
    private String specJson;

    private String specHash;

    private Long salePrice;

    private Long marketPrice;

    private Long costPrice;

    private String currency;

    private Integer weightGram;

    /** 1=启用，0=禁用 */
    private Integer status;

    /** 销售模式：1 普通销售 2 秒杀专供 */
    private Integer saleMode;

    @TableLogic
    private Integer deleted;
}
