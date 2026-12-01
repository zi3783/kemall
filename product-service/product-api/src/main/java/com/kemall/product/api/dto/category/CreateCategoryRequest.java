package com.kemall.product.api.dto.category;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 创建分类请求（平台分类、商家分类共用）。
 */
@Data
public class CreateCategoryRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 父分类 ID，0 或为空表示根分类 */
    private Long parentId;

    @NotBlank(message = "分类编码不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_-]{2,64}$",
            message = "分类编码只能包含字母、数字、下划线和中划线，长度 2-64")
    private String categoryCode;

    @NotBlank(message = "分类名称不能为空")
    @Size(max = 128, message = "分类名称最长 128 个字符")
    private String categoryName;

    @Size(max = 512, message = "分类图标地址最长 512 个字符")
    private String icon;

    /** 排序值，越小越靠前，默认 0 */
    @Min(value = 0, message = "排序值不能为负数")
    private Integer sortNo;

    /** 状态：0=禁用，1=启用，默认启用 */
    private Integer status;

    @Size(max = 512, message = "分类描述最长 512 个字符")
    private String description;
}
