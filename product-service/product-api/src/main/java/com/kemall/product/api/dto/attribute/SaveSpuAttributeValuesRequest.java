package com.kemall.product.api.dto.attribute;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * SPU 属性值批量保存请求（整体覆盖）。
 */
@Data
public class SaveSpuAttributeValuesRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @Valid
    @NotEmpty(message = "属性值列表不能为空")
    @Size(max = 200, message = "单次最多保存 200 个属性值")
    private List<SpuAttributeValueItem> items;
}
