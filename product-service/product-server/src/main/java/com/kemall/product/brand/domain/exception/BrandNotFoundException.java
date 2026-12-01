package com.kemall.product.brand.domain.exception;

import java.util.Map;

/**
 * 品牌不存在。
 */
public class BrandNotFoundException extends BrandDomainException {

    private static final long serialVersionUID = 1L;

    public BrandNotFoundException(Long brandId) {
        super(BrandErrorCode.BRAND_NOT_FOUND, Map.of("brandId", brandId));
    }
}
