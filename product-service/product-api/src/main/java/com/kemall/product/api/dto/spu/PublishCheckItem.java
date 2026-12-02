package com.kemall.product.api.dto.spu;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 发布校验单项结果。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PublishCheckItem implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 校验项编码，如 BASIC_INFO / PLATFORM_CATEGORY / SKU_EXISTS */
    private String code;

    private String message;

    private boolean passed;
}
