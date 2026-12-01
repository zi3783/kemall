package com.kemall.product.specification.infrastructure.persistence.mapper;

import lombok.Data;

import java.io.Serializable;

/**
 * SKU 规格快照（product_sku.spec_json / spec_hash）。
 */
@Data
public class SkuSpecSnapshot implements Serializable {

    private static final long serialVersionUID = 1L;

    private String specJson;

    private String specHash;
}
