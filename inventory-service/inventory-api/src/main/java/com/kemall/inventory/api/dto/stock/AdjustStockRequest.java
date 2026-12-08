package com.kemall.inventory.api.dto.stock;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 库存调整请求（增量）。
 */
@Data
public class AdjustStockRequest {

    @NotNull(message = "SKU ID 不能为空")
    private Long skuId;

    @NotNull(message = "仓库 ID 不能为空")
    private Long warehouseId;

    /** 调整增量，可正可负，不能为 0 */
    private Long delta;
}
