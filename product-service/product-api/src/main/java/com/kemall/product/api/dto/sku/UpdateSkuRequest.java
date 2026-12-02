package com.kemall.product.api.dto.sku;

import com.kemall.product.api.dto.specification.SkuSpecificationBindItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 修改 SKU 请求（SKU 编码不可修改；specItems 为空表示不改规格）。
 */
@Data
public class UpdateSkuRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "SKU 名称不能为空")
    @Size(max = 256, message = "SKU 名称最长 256 个字符")
    private String skuName;

    @Size(max = 64, message = "条码最长 64 个字符")
    private String barcode;

    @Min(value = 0, message = "销售价不能为负数")
    private Long salePrice;

    @Min(value = 0, message = "市场价不能为负数")
    private Long marketPrice;

    /** 需要 product:shop:spu:sku:cost:update 权限；传 null 表示不修改 */
    @Min(value = 0, message = "成本价不能为负数")
    private Long costPrice;

    /** 传空串表示清除成本价 */
    private Boolean clearCostPrice;

    private String currency;

    @Min(value = 0, message = "重量不能为负数")
    private Integer weightGram;

    /** 为空表示不修改规格；上架中的商品不允许修改 */
    @Valid
    private List<SkuSpecificationBindItem> specItems;
}
