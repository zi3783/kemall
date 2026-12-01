package com.kemall.product.api.dto.specification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 修改规格维度请求（规格编码不可修改，避免已生成 SKU 的 spec_json 键失效）。
 */
@Data
public class UpdateSpecificationRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "规格名称不能为空")
    @Size(max = 128, message = "规格名称最长 128 个字符")
    private String specName;

    private Integer sortNo;
}
