package com.kemall.product.api.dto.sku;

import com.kemall.product.api.dto.specification.SkuSpecificationBindItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 新增 SKU 请求（价格均为最小货币单位）。
 */
@Data
public class CreateSkuRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "SKU 编码不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_-]{1,64}$",
            message = "SKU 编码只能包含字母、数字、下划线和中划线，长度 1-64")
    private String skuCode;

    @Size(max = 256, message = "SKU 名称最长 256 个字符")
    private String skuName;

    @Size(max = 64, message = "条码最长 64 个字符")
    private String barcode;

    @NotNull(message = "销售价不能为空")
    @Min(value = 0, message = "销售价不能为负数")
    private Long salePrice;

    @Min(value = 0, message = "市场价不能为负数")
    private Long marketPrice;

    /** 需要 product:shop:spu:sku:cost:update 权限 */
    @Min(value = 0, message = "成本价不能为负数")
    private Long costPrice;

    /** 默认 TWD，需为 3 位大写字母 */
    private String currency;

    @Min(value = 0, message = "重量不能为负数")
    private Integer weightGram;

    /** 规格绑定；无规格商品传空 */
    @Valid
    private List<SkuSpecificationBindItem> specItems;
}
