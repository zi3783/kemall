package com.kemall.product.api.dto.attribute;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 新增属性请求（作用域由访问路径决定，请求体不含 scope）。
 */
@Data
public class CreateAttributeRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "属性编码不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_-]{2,64}$",
            message = "属性编码只能包含字母、数字、下划线和中划线，长度 2-64")
    private String attributeCode;

    @NotBlank(message = "属性名称不能为空")
    @Size(max = 128, message = "属性名称最长 128 个字符")
    private String attributeName;

    /** 1=文本，2=数值，3=单选，4=多选，5=布尔 */
    @NotNull(message = "属性输入类型不能为空")
    private Integer inputType;

    /** 单选/多选必填，其他类型必须为空 */
    @Valid
    @Size(max = 200, message = "选项数量最多 200 个")
    private List<AttributeOption> options;

    /** 是否必填：0=否，1=是 */
    private Integer required;

    /** 是否可搜索：0=否，1=是 */
    private Integer searchable;

    /** 是否可筛选：0=否，1=是 */
    private Integer filterable;

    /** 状态：0=禁用，1=启用，默认启用 */
    private Integer status;
}
