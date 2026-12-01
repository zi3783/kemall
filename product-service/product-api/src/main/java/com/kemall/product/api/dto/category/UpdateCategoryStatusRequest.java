package com.kemall.product.api.dto.category;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 分类启停请求。
 */
@Data
public class UpdateCategoryStatusRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 状态：0=禁用，1=启用 */
    @NotNull(message = "状态不能为空")
    private Integer status;
}
