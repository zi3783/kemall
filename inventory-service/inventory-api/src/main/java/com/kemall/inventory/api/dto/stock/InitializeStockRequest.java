package com.kemall.inventory.api.dto.stock;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 库存初始化请求。
 */
@Data
public class InitializeStockRequest {

    @NotNull(message = "SKU ID 不能为空")
    private Long skuId;

    @NotNull(message = "仓库 ID 不能为空")
    private Long warehouseId;

    /** 初始实物在库数量，>=0 */
    private Long onHandQty;

    /** 安全库存，>=0，缺省 0 */
    private Long safetyQty;
}
