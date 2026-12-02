package com.kemall.product.api.dto.sku;

import com.kemall.product.api.dto.specification.SkuSpecificationDetail;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * SKU 信息（costPrice 需 product:shop:spu:sku:cost:read 权限，否则为 null）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SkuInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long spuId;

    private String skuCode;

    private String skuName;

    private String barcode;

    private Long salePrice;

    private Long marketPrice;

    private Long costPrice;

    private String currency;

    private Integer weightGram;

    /** 1=启用，0=禁用 */
    private Integer status;

    private Map<String, String> specJson;

    private String specHash;

    /** 规格名称组装，如「黑色 / S」 */
    private String specName;

    private List<SkuSpecificationDetail> specItems;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
