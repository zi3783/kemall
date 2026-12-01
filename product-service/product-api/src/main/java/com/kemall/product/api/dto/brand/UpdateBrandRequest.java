package com.kemall.product.api.dto.brand;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 修改品牌请求（品牌编码不可修改，状态走启停接口）。
 */
@Data
public class UpdateBrandRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "品牌名称不能为空")
    @Size(max = 128, message = "品牌名称最长 128 个字符")
    private String brandName;

    @Size(max = 512, message = "品牌 Logo 地址最长 512 个字符")
    private String brandLogo;

    @Size(max = 512, message = "品牌描述最长 512 个字符")
    private String brandDescription;
}
