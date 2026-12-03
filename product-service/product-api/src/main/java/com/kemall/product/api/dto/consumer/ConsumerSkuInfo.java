package com.kemall.product.api.dto.consumer;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Map;

/**
 * 消费者 SKU（不含成本价）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConsumerSkuInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String skuCode;

    private String skuName;

    private Long salePrice;

    private Long marketPrice;

    private String currency;

    private Integer weightGram;

    private Integer status;

    /** 规格编码 → 规格值编码 */
    private Map<String, String> specJson;
}
