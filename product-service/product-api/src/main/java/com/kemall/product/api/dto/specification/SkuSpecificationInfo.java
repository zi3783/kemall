package com.kemall.product.api.dto.specification;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * SKU 规格绑定信息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SkuSpecificationInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long skuId;

    private Long spuId;

    private Map<String, String> specJson;

    private String specHash;

    private List<SkuSpecificationDetail> items;
}
