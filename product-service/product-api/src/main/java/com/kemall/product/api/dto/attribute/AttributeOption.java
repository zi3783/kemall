package com.kemall.product.api.dto.attribute;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 属性选项（仅单选、多选使用），存储于 product_attribute.options_json。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AttributeOption implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 选项值，商品属性值校验以此为准 */
    @NotBlank(message = "选项值不能为空")
    @Size(max = 64, message = "选项值最长 64 个字符")
    private String value;

    /** 选项展示名，为空时默认取 value */
    @Size(max = 128, message = "选项名称最长 128 个字符")
    private String label;
}
