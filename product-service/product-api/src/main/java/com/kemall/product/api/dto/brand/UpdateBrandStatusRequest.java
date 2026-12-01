package com.kemall.product.api.dto.brand;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 品牌启停请求。
 */
@Data
public class UpdateBrandStatusRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 状态：0=禁用，1=启用 */
    @NotNull(message = "状态不能为空")
    private Integer status;
}
