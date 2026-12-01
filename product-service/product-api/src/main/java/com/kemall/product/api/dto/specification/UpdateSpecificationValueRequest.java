package com.kemall.product.api.dto.specification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 修改规格值请求（规格值编码不可修改）。
 */
@Data
public class UpdateSpecificationValueRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "规格值名称不能为空")
    @Size(max = 128, message = "规格值名称最长 128 个字符")
    private String valueName;

    private Integer sortNo;
}
