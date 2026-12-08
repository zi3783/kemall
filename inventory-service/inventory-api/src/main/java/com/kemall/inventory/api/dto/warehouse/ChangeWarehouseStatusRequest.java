package com.kemall.inventory.api.dto.warehouse;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 仓库启用 / 停用请求。
 */
@Data
public class ChangeWarehouseStatusRequest {

    /** 1启用 2停用 */
    @NotNull(message = "仓库状态不能为空")
    private Integer status;
}
