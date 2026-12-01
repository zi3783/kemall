package com.kemall.product.api.dto.attribute;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 修改 SPU 单个属性值请求。
 */
@Data
public class UpdateSpuAttributeValueRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "属性值不能为空")
    private Object value;
}
