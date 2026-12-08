package com.kemall.inventory.api.dto.warehouse;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 调整店铺仓库绑定优先级请求。
 */
@Data
public class UpdateBindingPriorityRequest {

    @NotNull(message = "优先级不能为空")
    @Min(value = 0, message = "优先级不能小于 0")
    private Integer priority;
}
