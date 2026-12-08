package com.kemall.inventory.api.dto.warehouse;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 店铺绑定仓库请求。
 */
@Data
public class BindWarehouseRequest {

    @NotNull(message = "仓库 ID 不能为空")
    private Long warehouseId;

    /**
     * 是否设为默认仓：null 保持现状，true 设为默认，false 取消默认。
     */
    private Boolean isDefault;

    /** 分配优先级，数值越小优先级越高，缺省 100 */
    @Min(value = 0, message = "优先级不能小于 0")
    private Integer priority;
}
