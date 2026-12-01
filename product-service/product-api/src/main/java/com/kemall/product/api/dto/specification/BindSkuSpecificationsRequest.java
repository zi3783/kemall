package com.kemall.product.api.dto.specification;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * SKU 规格绑定请求（整体覆盖）。
 *
 * <p>无规格商品传空数组即可，服务端会写入空 spec_json 及其哈希。</p>
 */
@Data
public class BindSkuSpecificationsRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "规格绑定列表不能为空")
    @Valid
    @Size(max = 50, message = "单次最多绑定 50 个规格值")
    private List<SkuSpecificationBindItem> items;
}
