package com.kemall.product.api.dto.attribute;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * SPU 属性值条目。
 *
 * <p>value 的 JSON 形态随属性类型变化：文本=字符串，数值=数字，布尔=布尔，
 * 单选=字符串，多选=字符串数组。</p>
 */
@Data
public class SpuAttributeValueItem implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "属性 ID 不能为空")
    private Long attributeId;

    @NotNull(message = "属性值不能为空")
    private Object value;
}
