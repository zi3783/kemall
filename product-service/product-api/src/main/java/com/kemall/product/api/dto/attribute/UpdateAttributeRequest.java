package com.kemall.product.api.dto.attribute;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 修改属性请求（属性编码、作用域不可修改，状态走启停接口）。
 */
@Data
public class UpdateAttributeRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "属性名称不能为空")
    @Size(max = 128, message = "属性名称最长 128 个字符")
    private String attributeName;

    /** 1=文本，2=数值，3=单选，4=多选，5=布尔；为空表示不修改 */
    private Integer inputType;

    @Valid
    @Size(max = 200, message = "选项数量最多 200 个")
    private List<AttributeOption> options;

    private Integer required;

    private Integer searchable;

    private Integer filterable;
}
