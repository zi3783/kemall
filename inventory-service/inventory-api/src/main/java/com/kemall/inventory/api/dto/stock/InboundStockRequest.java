package com.kemall.inventory.api.dto.stock;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 库存入库请求。
 */
@Data
public class InboundStockRequest {

    @NotNull(message = "SKU ID 不能为空")
    private Long skuId;

    @NotNull(message = "仓库 ID 不能为空")
    private Long warehouseId;

    /** 入库数量，>0 */
    private Long quantity;
}
