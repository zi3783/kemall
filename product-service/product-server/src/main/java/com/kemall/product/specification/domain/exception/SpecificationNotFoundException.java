package com.kemall.product.specification.domain.exception;

import java.util.Map;

/**
 * 规格不存在。
 */
public class SpecificationNotFoundException extends SpecificationDomainException {

    private static final long serialVersionUID = 1L;

    public SpecificationNotFoundException(Long specificationId) {
        super(SpecificationErrorCode.SPEC_NOT_FOUND, Map.of("specificationId", specificationId));
    }
}
