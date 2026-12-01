package com.kemall.product.api.dto.brand;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 创建品牌请求（平台品牌、租户品牌共用）。
 */
@Data
public class CreateBrandRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "品牌编码不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_-]{2,64}$",
            message = "品牌编码只能包含字母、数字、下划线和中划线，长度 2-64")
    private String brandCode;

    @NotBlank(message = "品牌名称不能为空")
    @Size(max = 128, message = "品牌名称最长 128 个字符")
    private String brandName;

    /** 品牌 Logo 地址 */
    @Size(max = 512, message = "品牌 Logo 地址最长 512 个字符")
    private String brandLogo;

    @Size(max = 512, message = "品牌描述最长 512 个字符")
    private String brandDescription;

    /** 状态：0=禁用，1=启用，默认启用 */
    private Integer status;
}
