package com.kemall.product.api.dto.category;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 修改分类请求。
 *
 * <p>分类编码不可修改；状态通过独立的启停接口变更。父分类可变更，服务端会重算层级与路径，
 * 并校验循环引用。</p>
 */
@Data
public class UpdateCategoryRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 父分类 ID，0 表示调整为根分类；为空表示保持不变 */
    private Long parentId;

    @NotBlank(message = "分类名称不能为空")
    @Size(max = 128, message = "分类名称最长 128 个字符")
    private String categoryName;

    @Size(max = 512, message = "分类图标地址最长 512 个字符")
    private String icon;

    @Min(value = 0, message = "排序值不能为负数")
    private Integer sortNo;

    @Size(max = 512, message = "分类描述最长 512 个字符")
    private String description;
}
