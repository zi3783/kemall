package com.kemall.product.api.dto.specification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 新增规格值请求。
 */
@Data
public class CreateSpecificationValueRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "规格值编码不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_-]{1,64}$",
            message = "规格值编码只能包含字母、数字、下划线和中划线，长度 1-64")
    private String valueCode;

    @NotBlank(message = "规格值名称不能为空")
    @Size(max = 128, message = "规格值名称最长 128 个字符")
    private String valueName;

    private Integer sortNo;
}
